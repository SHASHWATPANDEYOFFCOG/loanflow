package com.loanflow.service;

import com.loanflow.dto.TransitionRequest;
import com.loanflow.entity.*;
import com.loanflow.exception.BusinessRuleException;
import com.loanflow.exception.LoanNotFoundException;
import com.loanflow.event.LoanStatusChangedEvent;
import com.loanflow.repository.ApplicationStatusHistoryRepository;
import com.loanflow.repository.LoanApplicationRepository;
import com.loanflow.repository.RejectionReasonRepository;
import com.loanflow.repository.UserRepository;
import com.loanflow.security.UserPrincipal;
import com.loanflow.workflow.LoanStateMachine;
import com.loanflow.workflow.WorkflowAction;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static com.loanflow.config.CacheConfig.DASHBOARD_STATS;

/**
 * Executes workflow actions. Every transition: validates against the state machine and row-level
 * rules, writes an {@link ApplicationStatusHistory} row, updates SLA timers, evicts dashboard
 * stats and publishes a {@link LoanStatusChangedEvent} for async notifications.
 */
@Service
@RequiredArgsConstructor
public class LoanWorkflowService {

    private final LoanApplicationRepository loanRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final RejectionReasonRepository rejectionReasonRepository;
    private final UserRepository userRepository;
    private final LoanStateMachine stateMachine;
    private final LoanAccessGuard guard;
    private final SlaService slaService;
    private final ApplicationEventPublisher events;

    @Transactional
    @CacheEvict(value = DASHBOARD_STATS, allEntries = true)
    public LoanApplication perform(Long applicationId, WorkflowAction action, TransitionRequest request, UserPrincipal actor) {
        LoanApplication app = loanRepository.findWithDetailsById(applicationId)
                .orElseThrow(() -> new LoanNotFoundException(applicationId));
        guard.requireView(app, actor);
        LoanStatus target = resolveTarget(app, action, actor);
        return transition(app, target, request, actor);
    }

    /** Maps a UI action to the concrete next status for this application and role. */
    LoanStatus resolveTarget(LoanApplication app, WorkflowAction action, UserPrincipal actor) {
        return switch (action) {
            case SUBMIT -> LoanStatus.SUBMITTED;
            case PICK_UP -> LoanStatus.UNDER_REVIEW;
            case REJECT -> LoanStatus.REJECTED;
            case REQUEST_INFO -> LoanStatus.MORE_INFO_REQUIRED;
            case DISBURSE -> LoanStatus.DISBURSED;
            case APPROVE -> app.getStatus() == LoanStatus.OFFICER_APPROVED ? LoanStatus.MANAGER_APPROVED : LoanStatus.OFFICER_APPROVED;
        };
    }

    LoanApplication transition(LoanApplication app, LoanStatus target, TransitionRequest request, UserPrincipal actor) {
        LoanStatus from = app.getStatus();
        stateMachine.validate(from, target, actor.role(), app.getAmount());

        if (actor.role() == Role.APPLICANT) {
            guard.requireOwner(app, actor);
        }
        guard.requireOfficerCanAct(app, actor);

        String reasonCode = null;
        if (target == LoanStatus.REJECTED) {
            reasonCode = request == null ? null : request.reasonCode();
            if (reasonCode == null || reasonCode.isBlank()) {
                throw new BusinessRuleException("REASON_REQUIRED", "Choose a rejection reason so the applicant knows why");
            }
            if (!rejectionReasonRepository.existsById(reasonCode)) {
                throw new BusinessRuleException("UNKNOWN_REASON", "Unknown rejection reason " + reasonCode);
            }
        }
        if (actor.role() != Role.APPLICANT && (request == null || request.comment() == null || request.comment().isBlank())) {
            throw new BusinessRuleException("COMMENT_REQUIRED", "A comment is required for every decision");
        }

        Instant now = Instant.now();
        User actorUser = userRepository.getReferenceById(actor.id());
        app.setStatus(target);
        if (target == LoanStatus.SUBMITTED && app.getSubmittedAt() == null) {
            app.setSubmittedAt(now);
        }
        if (target == LoanStatus.UNDER_REVIEW && app.getAssignedOfficer() == null) {
            app.setAssignedOfficer(actorUser);
        }
        if (target == LoanStatus.REJECTED) {
            app.setRejectionReasonCode(reasonCode);
        }
        if (stateMachine.isDecision(target, app.getAmount())) {
            app.setDecidedAt(now);
        }
        slaService.onStatusEntered(app, now);
        loanRepository.save(app);

        String comment = request != null && request.comment() != null && !request.comment().isBlank()
                ? request.comment().trim() : defaultComment(from, target);
        historyRepository.save(ApplicationStatusHistory.builder()
                .application(app)
                .fromStatus(from)
                .toStatus(target)
                .changedBy(actorUser)
                .comment(comment)
                .changedAt(now)
                .build());

        User applicant = app.getApplicant();
        events.publishEvent(new LoanStatusChangedEvent(app.getId(), app.getApplicationNumber(), applicant.getId(),
                applicant.getEmail(), applicant.getFullName(), from, target, comment, reasonCode,
                app.getAssignedOfficer() == null ? null : app.getAssignedOfficer().getId(), actor.id(), app.getAmount(),
                stateMachine.requiresManagerApproval(app.getAmount()), app.getExpectedDecisionAt(), now));
        return app;
    }

    /** UI actions this user may take on this application right now (drives which buttons render). */
    public List<String> allowedActions(LoanApplication app, UserPrincipal actor) {
        List<String> actions = new ArrayList<>();
        boolean owner = app.isOwnedBy(actor.id());
        if (actor.role() == Role.APPLICANT && !owner) {
            return actions;
        }
        if (owner && LoanAccessGuard.EDITABLE.contains(app.getStatus())) {
            actions.add("EDIT");
            actions.add("UPLOAD");
        }
        if (actor.role() == Role.LOAN_OFFICER && !guard.officerCanAct(app, actor)) {
            return actions;
        }
        for (LoanStatus target : stateMachine.availableTargets(app.getStatus(), actor.role(), app.getAmount())) {
            String action = WorkflowAction.forTarget(target).name();
            if (!actions.contains(action)) {
                actions.add(action);
            }
        }
        return actions;
    }

    private static String defaultComment(LoanStatus from, LoanStatus to) {
        if (to == LoanStatus.SUBMITTED) {
            return from == LoanStatus.MORE_INFO_REQUIRED ? "Resubmitted with the requested information" : "Application submitted";
        }
        return "Status changed to " + to;
    }

    /** Guard used by controllers for staff-only actions before any lookup. */
    public static void requireStaff(UserPrincipal actor) {
        if (!actor.isStaff()) {
            throw new AccessDeniedException("Only bank staff can do this");
        }
    }
}
