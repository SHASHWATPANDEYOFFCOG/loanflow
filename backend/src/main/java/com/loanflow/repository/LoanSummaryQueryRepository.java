package com.loanflow.repository;

import com.loanflow.dto.LoanSummaryDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface LoanSummaryQueryRepository {

    /** Paginated DTO projection: one select + one count query regardless of page size. */
    Page<LoanSummaryDto> searchSummaries(LoanSearchCriteria criteria, Pageable pageable);
}
