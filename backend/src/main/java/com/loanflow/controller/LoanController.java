package com.loanflow.controller;

import com.loanflow.dto.*;
import com.loanflow.entity.LoanStatus;
import com.loanflow.security.CurrentUser;
import com.loanflow.security.UserPrincipal;
import com.loanflow.service.*;
import com.loanflow.workflow.WorkflowAction;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/loans")
@RequiredArgsConstructor
@Validated
@Tag(name = "Loan applications")
public class LoanController {

    private final EmiCalculator emiCalculator;
    private final EligibilityService eligibilityService;
    private final AuthService authService;
    private final LoanApplicationService loanService;
    private final LoanWorkflowService workflowService;
    private final DocumentService documentService;
    private final FairScoreService fairScoreService;
    private final PathToYesService pathToYesService;

    // ---------- Calculator ----------

    @GetMapping("/emi")
    @Operation(summary = "EMI and full amortisation schedule (public)")
    public EmiResponse emi(@RequestParam @DecimalMin("1") BigDecimal principal,
                           @RequestParam @DecimalMin("0") BigDecimal rate,
                           @RequestParam @Min(1) @Max(480) int tenure) {
        return emiCalculator.schedule(principal, rate, tenure);
    }

    @GetMapping("/eligibility")
    @Operation(summary = "Check the 50% EMI-to-income rule; uses the declared income when monthlyIncome is omitted")
    public EligibilityResponse eligibility(@RequestParam @DecimalMin("1") BigDecimal amount,
                                           @RequestParam @DecimalMin("0") BigDecimal rate,
                                           @RequestParam @Min(1) @Max(480) int tenure,
                                           @RequestParam(required = false) BigDecimal monthlyIncome) {
        BigDecimal income = monthlyIncome != null ? monthlyIncome : authService.me(CurrentUser.get()).monthlyIncome();
        return eligibilityService.evaluate(amount, rate, tenure, income);
    }

    // ---------- Applicant ----------

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('APPLICANT')")
    @Operation(summary = "Start a new application as a draft")
    public LoanDetailDto create(@Valid @RequestBody LoanApplicationRequest request) {
        return loanService.createDraft(request, CurrentUser.get());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('APPLICANT')")
    @Operation(summary = "Update a draft (or an application returned for more information)")
    public LoanDetailDto update(@PathVariable Long id, @Valid @RequestBody LoanApplicationRequest request) {
        return loanService.updateDraft(id, request, CurrentUser.get());
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('APPLICANT')")
    public PageResponse<LoanSummaryDto> mine(@RequestParam(required = false) Set<LoanStatus> status,
                                             @RequestParam(required = false) String q,
                                             @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return loanService.listMine(CurrentUser.get(), status, q, pageable);
    }

    @GetMapping("/my/summary")
    @PreAuthorize("hasRole('APPLICANT')")
    public ApplicantSummaryDto summary() {
        return loanService.summary(CurrentUser.get());
    }

    @GetMapping("/{id}")
    public LoanDetailDto get(@PathVariable Long id) {
        return loanService.get(id, CurrentUser.get());
    }

    @GetMapping("/{id}/history")
    public List<StatusHistoryDto> history(@PathVariable Long id) {
        return loanService.history(id, CurrentUser.get());
    }

    // ---------- Workflow actions ----------

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('APPLICANT')")
    public LoanDetailDto submit(@PathVariable Long id, @RequestBody(required = false) TransitionRequest request) {
        return act(id, WorkflowAction.SUBMIT, request);
    }

    @PostMapping("/{id}/pick-up")
    @PreAuthorize("hasRole('LOAN_OFFICER')")
    @Operation(summary = "Officer picks up a submitted application (SUBMITTED → UNDER_REVIEW)")
    public LoanDetailDto pickUp(@PathVariable Long id, @RequestBody(required = false) TransitionRequest request) {
        TransitionRequest body = request != null && request.comment() != null && !request.comment().isBlank()
                ? request : new TransitionRequest("Picked up for review", null);
        return act(id, WorkflowAction.PICK_UP, body);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'MANAGER')")
    public LoanDetailDto approve(@PathVariable Long id, @Valid @RequestBody TransitionRequest request) {
        return act(id, WorkflowAction.APPROVE, request);
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'MANAGER')")
    @Operation(summary = "Reject with a mandatory comment and rejection reason code")
    public LoanDetailDto reject(@PathVariable Long id, @Valid @RequestBody TransitionRequest request) {
        return act(id, WorkflowAction.REJECT, request);
    }

    @PostMapping("/{id}/request-info")
    @PreAuthorize("hasRole('LOAN_OFFICER')")
    public LoanDetailDto requestInfo(@PathVariable Long id, @Valid @RequestBody TransitionRequest request) {
        return act(id, WorkflowAction.REQUEST_INFO, request);
    }

    @PostMapping("/{id}/disburse")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public LoanDetailDto disburse(@PathVariable Long id, @Valid @RequestBody TransitionRequest request) {
        return act(id, WorkflowAction.DISBURSE, request);
    }

    private LoanDetailDto act(Long id, WorkflowAction action, TransitionRequest request) {
        UserPrincipal user = CurrentUser.get();
        workflowService.perform(id, action, request, user);
        return loanService.get(id, user);
    }

    // ---------- Documents & statements ----------

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('APPLICANT')")
    @Operation(summary = "Upload a PDF/JPG/PNG document (max 5 MB, type checked by content)")
    public DocumentDto uploadDocument(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return documentService.upload(id, file, CurrentUser.get());
    }

    @GetMapping("/{id}/documents")
    public List<DocumentDto> documents(@PathVariable Long id) {
        return documentService.list(id, CurrentUser.get());
    }

    @PostMapping(value = "/{id}/statement", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('APPLICANT')")
    @Operation(summary = "Upload a 6-month CSV bank statement and compute the FairScore")
    public FairScoreDto uploadStatement(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return fairScoreService.uploadStatement(id, file, CurrentUser.get());
    }

    @PostMapping("/{id}/statement/account-aggregator")
    @PreAuthorize("hasRole('APPLICANT')")
    @Operation(summary = "Mock Account Aggregator fetch after consent (demo personas: priya, arjun, karthik)")
    public FairScoreDto fetchViaAccountAggregator(@PathVariable Long id, @RequestBody AccountAggregatorRequest request) {
        if (request == null || !request.consent()) {
            throw new IllegalArgumentException("Consent is required to fetch account data");
        }
        return fairScoreService.fetchFromAccountAggregator(id, request.accountHandle(), CurrentUser.get());
    }

    @GetMapping("/{id}/fairscore")
    public FairScoreDto fairScore(@PathVariable Long id) {
        return fairScoreService.get(id, CurrentUser.get());
    }

    @GetMapping("/{id}/path-to-yes")
    @Operation(summary = "Nearest eligible amount, tenure and co-applicant income")
    public PathToYesDto pathToYes(@PathVariable Long id) {
        return pathToYesService.compute(id, CurrentUser.get());
    }

    public record AccountAggregatorRequest(String accountHandle, boolean consent) {}
}
