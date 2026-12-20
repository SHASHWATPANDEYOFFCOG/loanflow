package com.loanflow.service;

import com.loanflow.dto.*;
import com.loanflow.entity.*;
import com.loanflow.exception.BusinessRuleException;
import com.loanflow.exception.LoanNotFoundException;
import com.loanflow.exception.ResourceNotFoundException;
import com.loanflow.mapper.LoanProductMapper;
import com.loanflow.mapper.NotificationMapper;
import com.loanflow.mapper.UserMapper;
import com.loanflow.repository.*;
import com.loanflow.security.UserPrincipal;
import com.loanflow.workflow.LoanStateMachine;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.*;

@Service
@RequiredArgsConstructor
public class LoanApplicationService {

    private final LoanApplicationRepository loanRepository;
    private final LoanProductRepository productRepository;
    private final UserRepository userRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final DocumentRepository documentRepository;
    private final BankStatementRepository statementRepository;
    private final StatementTransactionRepository transactionRepository;
    private final RejectionReasonRepository rejectionReasonRepository;
    private final FairScoreResultRepository fairScoreResultRepository;
    private final EmiCalculator emiCalculator;
    private final EligibilityService eligibilityService;
    private final FairScoreService fairScoreService;
    private final LoanWorkflowService workflowService;
    private final LoanStateMachine stateMachine;
    private final LoanAccessGuard guard;
    private final UserMapper userMapper;
    private final LoanProductMapper productMapper;
    private final NotificationMapper notificationMapper;

    @Transactional
    public LoanDetailDto createDraft(LoanApplicationRequest request, UserPrincipal actor) {
        User applicant = userRepository.findById(actor.id())
                .orElseThrow(() -> new ResourceNotFoundException("User", actor.id()));
        if (request.monthlyIncome() != null) {
            applicant.setMonthlyIncome(request.monthlyIncome());
        }
        LoanProduct product = activeProduct(request.productId());
        validateAgainstProduct(product, request.amount(), request.tenureMonths());

        LoanApplication app = new LoanApplication();
        app.setApplicationNumber(String.format("LN-%d-%06d", Year.now(ZoneOffset.UTC).getValue(),
                loanRepository.nextApplicationNumber()));
        app.setApplicant(applicant);
        app.setStatus(LoanStatus.DRAFT);
        applyRequest(app, product, request);
        loanRepository.save(app);

        historyRepository.save(ApplicationStatusHistory.builder()
                .application(app).fromStatus(null).toStatus(LoanStatus.DRAFT).changedBy(applicant)
                .comment("Application started").changedAt(app.getCreatedAt()).build());
        return toDetail(app, actor);
    }

    @Transactional
    public LoanDetailDto updateDraft(Long id, LoanApplicationRequest request, UserPrincipal actor) {
        LoanApplication app = load(id);
        guard.requireView(app, actor);
        guard.requireOwner(app, actor);
        guard.requireEditable(app);
        if (request.monthlyIncome() != null) {
            app.getApplicant().setMonthlyIncome(request.monthlyIncome());
        }
        LoanProduct product = activeProduct(request.productId());
        validateAgainstProduct(product, request.amount(), request.tenureMonths());
        applyRequest(app, product, request);
        loanRepository.save(app);
        fairScoreService.rescoreIfAssessed(app, app.getApplicant());
        return toDetail(app, actor);
    }

    @Transactional(readOnly = true)
    public LoanDetailDto get(Long id, UserPrincipal actor) {
        LoanApplication app = load(id);
        guard.requireView(app, actor);
        return toDetail(app, actor);
    }

    @Transactional(readOnly = true)
    public PageResponse<LoanSummaryDto> listMine(UserPrincipal actor, Set<LoanStatus> statuses, String query, Pageable pageable) {
        LoanSearchCriteria criteria = LoanSearchCriteria.builder()
                .applicantId(actor.id()).statuses(statuses).query(query).build();
        return PageResponse.from(loanRepository.searchSummaries(criteria, pageable));
    }

    @Transactional(readOnly = true)
    public ApplicantSummaryDto summary(UserPrincipal actor) {
        long total = 0, drafts = 0, inProgress = 0, approved = 0, rejected = 0;
        BigDecimal approvedAmount = BigDecimal.ZERO;
        for (Object[] row : loanRepository.applicantStatusSummary(actor.id())) {
            LoanStatus status = (LoanStatus) row[0];
            long count = ((Number) row[1]).longValue();
            total += count;
            if (status == LoanStatus.DRAFT) {
                drafts += count;
            } else if (status == LoanStatus.REJECTED) {
                rejected += count;
            } else if (status == LoanStatus.DISBURSED || status == LoanStatus.MANAGER_APPROVED) {
                approved += count;
                approvedAmount = approvedAmount.add((BigDecimal) row[2]);
            } else {
                inProgress += count;
            }
        }
        List<FairScoreResult> latest = fairScoreResultRepository.findLatestForApplicant(actor.id(), PageRequest.of(0, 1));
        Optional<LoanApplication> next = loanRepository
                .findFirstByApplicantIdAndStatusInAndExpectedDecisionAtNotNullOrderByExpectedDecisionAtAsc(
                        actor.id(), EnumSet.of(LoanStatus.SUBMITTED, LoanStatus.UNDER_REVIEW, LoanStatus.OFFICER_APPROVED));
        FairScoreResult f = latest.isEmpty() ? null : latest.get(0);
        return new ApplicantSummaryDto(total, drafts, inProgress, approved, rejected, approvedAmount,
                f == null ? null : f.getScore(), f == null ? null : f.getBand(),
                f == null ? null : f.getApplication().getId(),
                next.map(LoanApplication::getExpectedDecisionAt).orElse(null),
                next.map(LoanApplication::getApplicationNumber).orElse(null));
    }

    @Transactional(readOnly = true)
    public List<StatusHistoryDto> history(Long id, UserPrincipal actor) {
        LoanApplication app = load(id);
        guard.requireView(app, actor);
        return historyRepository.findByApplicationIdOrderByChangedAtAscIdAsc(id).stream()
                .map(h -> toHistoryDto(h, app.getApplicationNumber()))
                .toList();
    }

    public LoanDetailDto toDetail(LoanApplication app, UserPrincipal actor) {
        List<DocumentDto> documents = documentRepository.findByApplicationIdOrderByUploadedAtDesc(app.getId()).stream()
                .map(notificationMapper::toDto).toList();
        StatementSummaryDto statement = statementRepository.findFirstByApplicationIdOrderByUploadedAtDescIdDesc(app.getId())
                .map(this::toStatementDto).orElse(null);
        RejectionReasonDto reason = app.getRejectionReasonCode() == null ? null
                : rejectionReasonRepository.findById(app.getRejectionReasonCode()).map(notificationMapper::toDto).orElse(null);
        FairScoreDto fairScore = app.getFairScoreResult() == null ? null
                : fairScoreService.toDto(app.getFairScoreResult(), app);

        return new LoanDetailDto(app.getId(), app.getApplicationNumber(), app.getStatus(),
                productMapper.toDto(app.getLoanProduct()), app.getAmount(), app.getTenureMonths(), app.getInterestRate(),
                app.getEmi(), app.getPurpose(), app.getEmploymentType(), app.getEmployerName(), app.getCoApplicantIncome(),
                app.getRiskScore(), userMapper.toApplicant(app.getApplicant()),
                app.getAssignedOfficer() == null ? null : userMapper.toRef(app.getAssignedOfficer()),
                fairScore, reason, statement, documents, eligibilityService.evaluate(app),
                stateMachine.requiresManagerApproval(app.getAmount()), workflowService.allowedActions(app, actor),
                app.getCreatedAt(), app.getSubmittedAt(), app.getDecidedAt(), app.getStatusChangedAt(),
                app.getExpectedDecisionAt(), app.getSlaDueAt(), app.isSlaBreached());
    }

    public static StatusHistoryDto toHistoryDto(ApplicationStatusHistory h, String applicationNumber) {
        User by = h.getChangedBy();
        return new StatusHistoryDto(h.getId(), h.getApplication().getId(), applicationNumber, h.getFromStatus(),
                h.getToStatus(), by == null ? "System" : by.getFullName(), by == null ? null : by.getRole(),
                h.getComment(), h.getChangedAt());
    }

    private StatementSummaryDto toStatementDto(BankStatement s) {
        Map<String, BigDecimal> totals = new TreeMap<>();
        for (Object[] row : transactionRepository.totalsByCategory(s.getId())) {
            totals.put(((TransactionCategory) row[0]).name(), (BigDecimal) row[1]);
        }
        return new StatementSummaryDto(s.getId(), s.getFileName(), s.getSource(), s.getPeriodFrom(), s.getPeriodTo(),
                s.getTransactionCount(), s.getUploadedAt(), totals);
    }

    private void applyRequest(LoanApplication app, LoanProduct product, LoanApplicationRequest request) {
        app.setLoanProduct(product);
        app.setAmount(request.amount());
        app.setTenureMonths(request.tenureMonths());
        app.setInterestRate(product.getInterestRate());
        app.setEmi(emiCalculator.emi(request.amount(), product.getInterestRate(), request.tenureMonths()));
        app.setPurpose(request.purpose());
        app.setEmploymentType(request.employmentType());
        app.setEmployerName(request.employerName());
        app.setCoApplicantIncome(request.coApplicantIncome() != null && request.coApplicantIncome().signum() > 0
                ? request.coApplicantIncome() : null);
        BigDecimal income = eligibilityService.effectiveIncome(app);
        EligibilityResponse eligibility = eligibilityService.evaluateEmi(app.getEmi(), app.getAmount(),
                app.getTenureMonths(), income);
        app.setRiskScore(eligibility.riskScore());
    }

    private LoanProduct activeProduct(Long productId) {
        LoanProduct product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan product", productId));
        if (!product.isActive()) {
            throw new BusinessRuleException("PRODUCT_INACTIVE", product.getName() + " is not currently offered");
        }
        return product;
    }

    private void validateAgainstProduct(LoanProduct p, BigDecimal amount, int tenure) {
        if (amount.compareTo(p.getMinAmount()) < 0 || amount.compareTo(p.getMaxAmount()) > 0) {
            throw new BusinessRuleException("POLICY_LIMIT", p.getName() + " amount must be between ₹"
                    + p.getMinAmount().toPlainString() + " and ₹" + p.getMaxAmount().toPlainString());
        }
        if (tenure < p.getMinTenureMonths() || tenure > p.getMaxTenureMonths()) {
            throw new BusinessRuleException("POLICY_LIMIT", p.getName() + " tenure must be between "
                    + p.getMinTenureMonths() + " and " + p.getMaxTenureMonths() + " months");
        }
    }

    private LoanApplication load(Long id) {
        return loanRepository.findWithDetailsById(id).orElseThrow(() -> new LoanNotFoundException(id));
    }

    Instant now() {
        return Instant.now();
    }
}
