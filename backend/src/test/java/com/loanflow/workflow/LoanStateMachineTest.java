package com.loanflow.workflow;

import com.loanflow.TestFixtures;
import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.Role;
import com.loanflow.exception.InvalidStatusTransitionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;

import static com.loanflow.entity.LoanStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoanStateMachineTest {

    private static final BigDecimal SMALL = BigDecimal.valueOf(500_000);
    private static final BigDecimal THRESHOLD = BigDecimal.valueOf(1_000_000);
    private static final BigDecimal LARGE = BigDecimal.valueOf(2_500_000);

    private final LoanStateMachine machine = new LoanStateMachine(TestFixtures.loanFlowProperties());

    static Stream<Arguments> validTransitions() {
        return Stream.of(
                Arguments.of(DRAFT, SUBMITTED, Role.APPLICANT, SMALL),
                Arguments.of(MORE_INFO_REQUIRED, SUBMITTED, Role.APPLICANT, SMALL),
                Arguments.of(SUBMITTED, UNDER_REVIEW, Role.LOAN_OFFICER, SMALL),
                Arguments.of(UNDER_REVIEW, OFFICER_APPROVED, Role.LOAN_OFFICER, SMALL),
                Arguments.of(UNDER_REVIEW, REJECTED, Role.LOAN_OFFICER, SMALL),
                Arguments.of(UNDER_REVIEW, MORE_INFO_REQUIRED, Role.LOAN_OFFICER, SMALL),
                Arguments.of(OFFICER_APPROVED, MANAGER_APPROVED, Role.MANAGER, LARGE),
                Arguments.of(OFFICER_APPROVED, REJECTED, Role.MANAGER, LARGE),
                Arguments.of(OFFICER_APPROVED, DISBURSED, Role.MANAGER, SMALL),
                Arguments.of(OFFICER_APPROVED, DISBURSED, Role.ADMIN, SMALL),
                Arguments.of(MANAGER_APPROVED, DISBURSED, Role.MANAGER, LARGE),
                Arguments.of(MANAGER_APPROVED, DISBURSED, Role.ADMIN, LARGE));
    }

    @ParameterizedTest(name = "{0} → {1} by {2}")
    @MethodSource("validTransitions")
    void allowsEveryValidTransition(LoanStatus from, LoanStatus to, Role role, BigDecimal amount) {
        assertThatCode(() -> machine.validate(from, to, role, amount)).doesNotThrowAnyException();
        assertThat(machine.isAllowed(from, to, role, amount)).isTrue();
    }

    @ParameterizedTest(name = "{0} → {1} is not part of the workflow")
    @CsvSource({
            "DRAFT, UNDER_REVIEW", "DRAFT, OFFICER_APPROVED", "DRAFT, DISBURSED", "SUBMITTED, OFFICER_APPROVED",
            "SUBMITTED, REJECTED", "UNDER_REVIEW, DISBURSED", "UNDER_REVIEW, MANAGER_APPROVED", "REJECTED, SUBMITTED",
            "REJECTED, UNDER_REVIEW", "DISBURSED, REJECTED", "MANAGER_APPROVED, REJECTED", "MORE_INFO_REQUIRED, UNDER_REVIEW",
            "SUBMITTED, DRAFT"
    })
    void rejectsTransitionsOutsideTheWorkflow(LoanStatus from, LoanStatus to) {
        for (Role role : Role.values()) {
            assertThatThrownBy(() -> machine.validate(from, to, role, SMALL))
                    .isInstanceOf(InvalidStatusTransitionException.class);
        }
    }

    @Test
    void rejectsTheRightTransitionByTheWrongRole() {
        assertThatThrownBy(() -> machine.validate(UNDER_REVIEW, OFFICER_APPROVED, Role.APPLICANT, SMALL))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> machine.validate(SUBMITTED, UNDER_REVIEW, Role.MANAGER, SMALL))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> machine.validate(DRAFT, SUBMITTED, Role.LOAN_OFFICER, SMALL))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> machine.validate(OFFICER_APPROVED, MANAGER_APPROVED, Role.LOAN_OFFICER, LARGE))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void loansAboveThresholdNeedManagerApprovalBeforeDisbursement() {
        assertThat(machine.requiresManagerApproval(LARGE)).isTrue();
        assertThatThrownBy(() -> machine.validate(OFFICER_APPROVED, DISBURSED, Role.MANAGER, LARGE))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("manager approval");
    }

    @Test
    void loansAtOrBelowThresholdSkipManagerApproval() {
        assertThat(machine.requiresManagerApproval(THRESHOLD)).isFalse();
        assertThat(machine.isDecision(OFFICER_APPROVED, THRESHOLD)).isTrue();
        assertThat(machine.isDecision(OFFICER_APPROVED, THRESHOLD.add(BigDecimal.ONE))).isFalse();
        assertThatThrownBy(() -> machine.validate(OFFICER_APPROVED, MANAGER_APPROVED, Role.MANAGER, THRESHOLD))
                .isInstanceOf(InvalidStatusTransitionException.class);
        assertThatCode(() -> machine.validate(OFFICER_APPROVED, DISBURSED, Role.MANAGER, THRESHOLD)).doesNotThrowAnyException();
    }

    @Test
    void availableTargetsDriveTheUiButtons() {
        assertThat(machine.availableTargets(UNDER_REVIEW, Role.LOAN_OFFICER, SMALL))
                .isEqualTo(EnumSet.of(OFFICER_APPROVED, REJECTED, MORE_INFO_REQUIRED));
        assertThat(machine.availableTargets(OFFICER_APPROVED, Role.MANAGER, LARGE))
                .isEqualTo(EnumSet.of(MANAGER_APPROVED, REJECTED));
        assertThat(machine.availableTargets(OFFICER_APPROVED, Role.MANAGER, SMALL)).isEqualTo(Set.of(DISBURSED));
        assertThat(machine.availableTargets(REJECTED, Role.ADMIN, SMALL)).isEmpty();
        assertThat(machine.availableTargets(DISBURSED, Role.MANAGER, LARGE)).isEmpty();
    }
}
