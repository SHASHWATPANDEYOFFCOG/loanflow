package com.loanflow.service;

import com.loanflow.dto.DashboardStatsDto;
import com.loanflow.dto.SlaOverviewDto;
import com.loanflow.entity.*;
import com.loanflow.repository.LoanApplicationRepository;
import com.loanflow.repository.SlaPolicyRepository;
import com.loanflow.repository.UserRepository;
import com.loanflow.workflow.LoanStateMachine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * "No silent applications": every bank-side status has a time budget. On submit the applicant gets
 * an expected decision time; the scheduled check marks breaches, alerts staff and, after twice the
 * budget, reassigns the application to the least-loaded officer.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SlaService {

    static final Set<LoanStatus> REASSIGNABLE = EnumSet.of(LoanStatus.SUBMITTED, LoanStatus.UNDER_REVIEW);
    static final Duration DUE_SOON_WINDOW = Duration.ofHours(6);

    private final SlaPolicyRepository slaPolicyRepository;
    private final LoanApplicationRepository loanRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final LoanStateMachine stateMachine;

    public Map<LoanStatus, Integer> policyHours() {
        Map<LoanStatus, Integer> hours = new EnumMap<>(LoanStatus.class);
        slaPolicyRepository.findAll().forEach(p -> hours.put(p.getStatus(), p.getMaxHours()));
        return hours;
    }

    /** Called by the workflow whenever an application enters a new status. */
    public void onStatusEntered(LoanApplication app, Instant now) {
        Map<LoanStatus, Integer> hours = policyHours();
        app.setStatusChangedAt(now);
        app.setSlaBreached(false);
        app.setSlaEscalated(false);
        Integer budget = hours.get(app.getStatus());
        app.setSlaDueAt(budget == null ? null : now.plus(Duration.ofHours(budget)));

        if (app.getStatus() == LoanStatus.SUBMITTED) {
            int total = hours.getOrDefault(LoanStatus.SUBMITTED, 0) + hours.getOrDefault(LoanStatus.UNDER_REVIEW, 0);
            if (stateMachine.requiresManagerApproval(app.getAmount())) {
                total += hours.getOrDefault(LoanStatus.OFFICER_APPROVED, 0);
            }
            app.setExpectedDecisionAt(now.plus(Duration.ofHours(total)));
        } else if (app.getStatus() == LoanStatus.MORE_INFO_REQUIRED) {
            app.setExpectedDecisionAt(null); // the clock is with the applicant now
        }
    }

    /** Runs from the scheduler; returns counts so tests and logs can see what happened. */
    @Transactional
    public CheckResult checkBreaches(Instant now) {
        Map<LoanStatus, Integer> hours = policyHours();
        int breached = 0;
        int reassigned = 0;
        int escalated = 0;

        List<User> managers = userRepository.findByRoleAndEnabledTrue(Role.MANAGER);
        for (LoanApplication app : loanRepository.findNewlyBreached(hours.keySet(), now)) {
            app.setSlaBreached(true);
            breached++;
            String text = app.getApplicationNumber() + " has exceeded its " + hours.get(app.getStatus())
                    + "h SLA in " + app.getStatus().name().replace('_', ' ').toLowerCase(Locale.ROOT) + ".";
            if (app.getAssignedOfficer() != null) {
                notificationService.create(app.getAssignedOfficer().getId(), app.getId(), "SLA breached", text);
            }
            managers.forEach(m -> notificationService.create(m.getId(), app.getId(), "SLA breached", text));
        }

        for (LoanApplication app : loanRepository.findBreachedNotEscalated(hours.keySet())) {
            Integer budget = hours.get(app.getStatus());
            if (budget == null || now.isBefore(app.getStatusChangedAt().plus(Duration.ofHours(2L * budget)))) {
                continue;
            }
            app.setSlaEscalated(true);
            escalated++;
            if (REASSIGNABLE.contains(app.getStatus()) && reassign(app, managers)) {
                reassigned++;
            }
        }
        if (breached + escalated > 0) {
            log.info("SLA check: {} newly breached, {} escalated, {} reassigned", breached, escalated, reassigned);
        }
        return new CheckResult(breached, escalated, reassigned);
    }

    private boolean reassign(LoanApplication app, List<User> managers) {
        Long currentId = app.getAssignedOfficer() == null ? null : app.getAssignedOfficer().getId();
        Optional<Long> target = leastLoadedOfficer(currentId);
        if (target.isEmpty()) {
            return false;
        }
        User officer = userRepository.getReferenceById(target.get());
        app.setAssignedOfficer(officer);
        String text = app.getApplicationNumber() + " was auto-reassigned after exceeding twice its SLA.";
        notificationService.create(target.get(), app.getId(), "Application reassigned to you", text);
        if (currentId != null) {
            notificationService.create(currentId, app.getId(), "Application reassigned", text);
        }
        managers.forEach(m -> notificationService.create(m.getId(), app.getId(), "SLA escalation", text));
        return true;
    }

    public Optional<Long> leastLoadedOfficer(Long excludeOfficerId) {
        return workload().stream()
                .map(DashboardStatsDto.OfficerWorkload::officerId)
                .filter(id -> !id.equals(excludeOfficerId))
                .findFirst();
    }

    @Transactional(readOnly = true)
    public List<DashboardStatsDto.OfficerWorkload> workload() {
        return userRepository.officerWorkload(EnumSet.of(LoanStatus.SUBMITTED, LoanStatus.UNDER_REVIEW)).stream()
                .map(r -> new DashboardStatsDto.OfficerWorkload((Long) r[0], (String) r[1],
                        ((Number) r[2]).longValue(), ((Number) r[3]).longValue()))
                .toList();
    }

    @Transactional(readOnly = true)
    public SlaOverviewDto overview(List<DashboardStatsDto.StageDuration> stageDurations) {
        Instant now = Instant.now();
        Set<LoanStatus> tracked = policyHours().keySet();
        long breached = loanRepository.countBySlaBreachedTrueAndStatusIn(tracked);
        long dueSoon = loanRepository.countByStatusInAndSlaBreachedFalseAndSlaDueAtBetween(tracked, now, now.plus(DUE_SOON_WINDOW));
        long open = loanRepository.countByStatusInAndSlaBreachedFalse(tracked);
        List<SlaOverviewDto.SlaPolicyDto> policies = slaPolicyRepository.findAll().stream()
                .map(p -> new SlaOverviewDto.SlaPolicyDto(p.getStatus().name(), p.getMaxHours()))
                .toList();
        return new SlaOverviewDto(breached, dueSoon, Math.max(0, open - dueSoon), policies, stageDurations, workload());
    }

    public record CheckResult(int newlyBreached, int escalated, int reassigned) {}
}
