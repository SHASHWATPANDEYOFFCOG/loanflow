package com.loanflow.service;

import com.loanflow.config.PerformanceMode;
import com.loanflow.dto.LoanSummaryDto;
import com.loanflow.dto.PageResponse;
import com.loanflow.entity.FairScoreResult;
import com.loanflow.entity.LoanApplication;
import com.loanflow.entity.User;
import com.loanflow.repository.LoanApplicationRepository;
import com.loanflow.repository.LoanSearchCriteria;
import com.loanflow.repository.LoanSpecifications;
import com.loanflow.repository.LoanSummaryQueryRepositoryImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReviewQueueService {

    private final LoanApplicationRepository loanRepository;
    private final PerformanceMode performanceMode;

    @Transactional(readOnly = true)
    public PageResponse<LoanSummaryDto> search(LoanSearchCriteria criteria, Pageable pageable) {
        if (performanceMode.baseline()) {
            return baseline(criteria, pageable);
        }
        // Optimised: one Criteria projection with explicit joins + composite (status, created_at) index.
        return PageResponse.from(loanRepository.searchSummaries(criteria, pageable));
    }

    /**
     * Original implementation, kept behind PERF_BASELINE=true. Loads entities, then each row lazily
     * loads applicant, product, officer and score: 1 + up to 4N queries for a page of N rows.
     */
    private PageResponse<LoanSummaryDto> baseline(LoanSearchCriteria criteria, Pageable pageable) {
        return PageResponse.from(loanRepository.findAll(LoanSpecifications.from(criteria), toEntitySort(pageable)),
                ReviewQueueService::toDto);
    }

    /**
     * Translates API sort keys to entity paths so both modes accept the same requests: {@code fairScore}
     * becomes {@code fairScoreResult.score}, and unknown keys are dropped, as the optimised query does.
     */
    static Pageable toEntitySort(Pageable pageable) {
        Sort sort = Sort.by(pageable.getSort().stream()
                .filter(o -> "fairScore".equals(o.getProperty()) || LoanSummaryQueryRepositoryImpl.SORTABLE.containsKey(o.getProperty()))
                .map(o -> "fairScore".equals(o.getProperty()) ? o.withProperty("fairScoreResult.score")
                        : o.withProperty(LoanSummaryQueryRepositoryImpl.SORTABLE.get(o.getProperty())))
                .toList());
        if (sort.isUnsorted()) {
            sort = Sort.by(Sort.Direction.DESC, "createdAt");
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort.and(Sort.by(Sort.Direction.DESC, "id")));
    }

    static LoanSummaryDto toDto(LoanApplication a) {
        User applicant = a.getApplicant();
        User officer = a.getAssignedOfficer();
        FairScoreResult score = a.getFairScoreResult();
        return new LoanSummaryDto(a.getId(), a.getApplicationNumber(), applicant.getId(), applicant.getFullName(),
                a.getLoanProduct().getName(), a.getAmount(), a.getTenureMonths(), a.getEmi(), a.getStatus(),
                score == null ? null : score.getScore(), score == null ? null : score.getBand(), a.getRiskScore(),
                officer == null ? null : officer.getId(), officer == null ? null : officer.getFullName(),
                a.getCreatedAt(), a.getSubmittedAt(), a.getExpectedDecisionAt(), a.getSlaDueAt(), a.isSlaBreached());
    }
}
