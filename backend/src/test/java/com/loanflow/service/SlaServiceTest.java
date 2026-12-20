package com.loanflow.service;

import com.loanflow.entity.*;
import com.loanflow.repository.LoanApplicationRepository;
import com.loanflow.repository.LoanProductRepository;
import com.loanflow.repository.NotificationRepository;
import com.loanflow.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SlaServiceTest {

    @Autowired
    SlaService slaService;
    @Autowired
    LoanApplicationRepository loanRepository;
    @Autowired
    LoanProductRepository productRepository;
    @Autowired
    UserRepository userRepository;
    @Autowired
    NotificationRepository notificationRepository;

    User busyOfficer;
    User freeOfficer;
    User manager;
    User applicant;

    @BeforeEach
    void setUp() {
        // Disable officers from other tests so "least loaded" is deterministic here
        userRepository.findByRoleAndEnabledTrue(Role.LOAN_OFFICER).forEach(u -> u.setEnabled(false));
        busyOfficer = user("Busy Officer", Role.LOAN_OFFICER);
        freeOfficer = user("Free Officer", Role.LOAN_OFFICER);
        manager = user("SLA Manager", Role.MANAGER);
        applicant = user("SLA Applicant", Role.APPLICANT);
        for (int i = 0; i < 3; i++) { // give the busy officer some workload
            app(LoanStatus.UNDER_REVIEW, busyOfficer, Instant.now(), 48);
        }
    }

    @Test
    void setsExpectedDecisionTimeOnSubmit() {
        LoanApplication a = app(LoanStatus.SUBMITTED, null, Instant.now(), 24);
        Instant now = Instant.parse("2026-12-20T10:00:00Z");
        slaService.onStatusEntered(a, now);
        // SUBMITTED 24h + UNDER_REVIEW 48h for a loan below the manager threshold
        assertThat(a.getExpectedDecisionAt()).isEqualTo(now.plus(Duration.ofHours(72)));
        assertThat(a.getSlaDueAt()).isEqualTo(now.plus(Duration.ofHours(24)));
        assertThat(a.isSlaBreached()).isFalse();
    }

    @Test
    void marksBreachAndNotifiesOfficerAndManager() {
        Instant now = Instant.now();
        LoanApplication late = app(LoanStatus.UNDER_REVIEW, busyOfficer, now.minus(Duration.ofHours(60)), 48);
        LoanApplication onTime = app(LoanStatus.UNDER_REVIEW, busyOfficer, now.minus(Duration.ofHours(10)), 48);

        SlaService.CheckResult result = slaService.checkBreaches(now);

        assertThat(result.newlyBreached()).isGreaterThanOrEqualTo(1);
        assertThat(late.isSlaBreached()).isTrue();
        assertThat(late.isSlaEscalated()).isFalse(); // 60h < 2 × 48h
        assertThat(late.getAssignedOfficer()).isEqualTo(busyOfficer);
        assertThat(onTime.isSlaBreached()).isFalse();
        assertThat(notificationRepository.findByApplicationId(late.getId()))
                .extracting(n -> n.getUser().getId())
                .contains(busyOfficer.getId(), manager.getId());
    }

    @Test
    void reassignsToLeastLoadedOfficerAfterTwiceTheSla() {
        Instant now = Instant.now();
        LoanApplication stuck = app(LoanStatus.UNDER_REVIEW, busyOfficer, now.minus(Duration.ofHours(100)), 48);

        slaService.checkBreaches(now);

        assertThat(stuck.isSlaBreached()).isTrue();
        assertThat(stuck.isSlaEscalated()).isTrue();
        assertThat(stuck.getAssignedOfficer().getId()).isEqualTo(freeOfficer.getId());
        assertThat(notificationRepository.findByApplicationId(stuck.getId()))
                .anyMatch(n -> n.getUser().getId().equals(freeOfficer.getId()) && n.getTitle().contains("reassigned"));

        // Escalation happens once, not every 30 minutes
        SlaService.CheckResult again = slaService.checkBreaches(now.plus(Duration.ofMinutes(30)));
        assertThat(again.reassigned()).isZero();
    }

    @Test
    void unassignedSubmissionIsAssignedAfterTwiceTheSla() {
        Instant now = Instant.now();
        LoanApplication waiting = app(LoanStatus.SUBMITTED, null, now.minus(Duration.ofHours(50)), 24);
        slaService.checkBreaches(now);
        assertThat(waiting.getAssignedOfficer()).isNotNull();
        assertThat(waiting.getAssignedOfficer().getId()).isEqualTo(freeOfficer.getId());
    }

    private User user(String name, Role role) {
        return userRepository.save(User.builder().fullName(name)
                .email(UUID.randomUUID() + "@sla.test").password("x").role(role).enabled(true).build());
    }

    private LoanApplication app(LoanStatus status, User officer, Instant enteredAt, int slaHours) {
        LoanProduct product = productRepository.findByActiveTrueOrderByIdAsc().get(0);
        LoanApplication a = new LoanApplication();
        a.setApplicationNumber("LN-T-" + UUID.randomUUID().toString().substring(0, 8));
        a.setApplicant(applicant);
        a.setLoanProduct(product);
        a.setAmount(BigDecimal.valueOf(600000));
        a.setTenureMonths(120);
        a.setInterestRate(product.getInterestRate());
        a.setEmi(BigDecimal.valueOf(7000));
        a.setStatus(status);
        a.setAssignedOfficer(officer);
        a.setStatusChangedAt(enteredAt);
        a.setSlaDueAt(enteredAt.plus(Duration.ofHours(slaHours)));
        return loanRepository.save(a);
    }
}
