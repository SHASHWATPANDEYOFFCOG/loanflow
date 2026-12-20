package com.loanflow.workflow;

import com.loanflow.config.LoanFlowProperties;
import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.Role;
import com.loanflow.exception.InvalidStatusTransitionException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static com.loanflow.entity.LoanStatus.*;
import static com.loanflow.entity.Role.*;

/**
 * Single source of truth for which status changes are legal, who may make them, and under which
 * condition. Services never set a status directly; they ask this class first.
 *
 * <pre>
 * DRAFT → SUBMITTED → UNDER_REVIEW → OFFICER_APPROVED → MANAGER_APPROVED → DISBURSED
 *                                  ↘ REJECTED            (loans above the threshold)
 * UNDER_REVIEW → MORE_INFO_REQUIRED → SUBMITTED
 * OFFICER_APPROVED → DISBURSED                           (loans at or below the threshold)
 * </pre>
 */
@Component
public class LoanStateMachine {

    private final BigDecimal managerThreshold;
    private final List<TransitionRule> rules;

    public LoanStateMachine(LoanFlowProperties properties) {
        this.managerThreshold = properties.workflow().managerApprovalThreshold();
        Predicate<BigDecimal> needsManager = this::requiresManagerApproval;
        Predicate<BigDecimal> any = amount -> true;
        this.rules = List.of(
                new TransitionRule(DRAFT, SUBMITTED, EnumSet.of(APPLICANT), any, null),
                new TransitionRule(MORE_INFO_REQUIRED, SUBMITTED, EnumSet.of(APPLICANT), any, null),
                new TransitionRule(SUBMITTED, UNDER_REVIEW, EnumSet.of(LOAN_OFFICER), any, null),
                new TransitionRule(UNDER_REVIEW, OFFICER_APPROVED, EnumSet.of(LOAN_OFFICER), any, null),
                new TransitionRule(UNDER_REVIEW, REJECTED, EnumSet.of(LOAN_OFFICER), any, null),
                new TransitionRule(UNDER_REVIEW, MORE_INFO_REQUIRED, EnumSet.of(LOAN_OFFICER), any, null),
                new TransitionRule(OFFICER_APPROVED, MANAGER_APPROVED, EnumSet.of(MANAGER), needsManager,
                        "Manager approval only applies to loans above the approval threshold"),
                new TransitionRule(OFFICER_APPROVED, REJECTED, EnumSet.of(MANAGER), needsManager,
                        "Loans at or below the threshold are final once the officer approves them"),
                new TransitionRule(OFFICER_APPROVED, DISBURSED, EnumSet.of(MANAGER, ADMIN), needsManager.negate(),
                        "Loans above the approval threshold need manager approval before disbursement"),
                new TransitionRule(MANAGER_APPROVED, DISBURSED, EnumSet.of(MANAGER, ADMIN), any, null));
    }

    public boolean requiresManagerApproval(BigDecimal amount) {
        return amount != null && amount.compareTo(managerThreshold) > 0;
    }

    public BigDecimal managerThreshold() {
        return managerThreshold;
    }

    /**
     * Throws if the transition is not allowed.
     *
     * @throws InvalidStatusTransitionException the move is not part of the workflow, or its condition fails
     * @throws AccessDeniedException            the move exists but this role may not make it
     */
    public void validate(LoanStatus from, LoanStatus to, Role role, BigDecimal amount) {
        TransitionRule rule = find(from, to).orElseThrow(() -> new InvalidStatusTransitionException(from, to));
        if (!rule.roles().contains(role)) {
            throw new AccessDeniedException("Role " + role + " cannot move an application from " + from + " to " + to);
        }
        if (!rule.condition().test(amount)) {
            throw new InvalidStatusTransitionException(from, to, rule.conditionMessage());
        }
    }

    public boolean isAllowed(LoanStatus from, LoanStatus to, Role role, BigDecimal amount) {
        return find(from, to).filter(r -> r.roles().contains(role) && r.condition().test(amount)).isPresent();
    }

    /** Statuses this role may move the application to right now. */
    public Set<LoanStatus> availableTargets(LoanStatus from, Role role, BigDecimal amount) {
        Set<LoanStatus> targets = EnumSet.noneOf(LoanStatus.class);
        rules.stream()
                .filter(r -> r.from() == from && r.roles().contains(role) && r.condition().test(amount))
                .forEach(r -> targets.add(r.to()));
        return targets;
    }

    public List<TransitionRule> rules() {
        return rules;
    }

    /** True when reaching this status is a final credit decision for the given amount. */
    public boolean isDecision(LoanStatus to, BigDecimal amount) {
        return to == REJECTED || to == MANAGER_APPROVED || (to == OFFICER_APPROVED && !requiresManagerApproval(amount));
    }

    private Optional<TransitionRule> find(LoanStatus from, LoanStatus to) {
        return rules.stream().filter(r -> r.from() == from && r.to() == to).findFirst();
    }

    public record TransitionRule(LoanStatus from, LoanStatus to, Set<Role> roles, Predicate<BigDecimal> condition,
                                 String conditionMessage) {
    }
}
