package com.loanflow.service;

import com.loanflow.config.PerformanceMode;
import com.loanflow.dto.DashboardStatsDto;
import com.loanflow.dto.DashboardStatsDto.MonthlyCount;
import com.loanflow.dto.DashboardStatsDto.ProductAmount;
import com.loanflow.dto.DashboardStatsDto.StageDuration;
import com.loanflow.entity.LoanApplication;
import com.loanflow.entity.LoanStatus;
import com.loanflow.repository.LoanApplicationRepository;
import com.loanflow.workflow.LoanStateMachine;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

import static com.loanflow.config.CacheConfig.DASHBOARD_STATS;

/**
 * Manager dashboard. The optimised version runs a handful of grouped SQL aggregates and is cached
 * in Redis for 5 minutes (evicted on every status change). The baseline version, kept behind
 * PERF_BASELINE=true, loads every application into memory and aggregates in Java.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final List<LoanStatus> STAGES = List.of(LoanStatus.SUBMITTED, LoanStatus.UNDER_REVIEW,
            LoanStatus.MORE_INFO_REQUIRED, LoanStatus.OFFICER_APPROVED, LoanStatus.MANAGER_APPROVED);

    private final LoanApplicationRepository loanRepository;
    private final SlaService slaService;
    private final LoanStateMachine stateMachine;
    private final PerformanceMode performanceMode;

    @Cacheable(value = DASHBOARD_STATS, key = "'global'", condition = "!@performanceMode.baseline()")
    @Transactional(readOnly = true)
    public DashboardStatsDto stats() {
        return performanceMode.baseline() ? baselineStats() : aggregateStats();
    }

    DashboardStatsDto aggregateStats() {
        Map<String, Long> counts = new LinkedHashMap<>();
        Arrays.stream(LoanStatus.values()).forEach(s -> counts.put(s.name(), 0L));
        loanRepository.countGroupedByStatus().forEach(r -> counts.put(((LoanStatus) r[0]).name(), ((Number) r[1]).longValue()));
        long total = counts.values().stream().mapToLong(Long::longValue).sum();

        Instant monthStart = YearMonth.now(IST).atDay(1).atStartOfDay(IST).toInstant();
        BigDecimal approvedThisMonth = loanRepository.sumApprovedAmountSince(LoanStatus.APPROVED, monthStart);
        Double avgSeconds = loanRepository.averageProcessingSeconds();

        Instant yearAgo = YearMonth.now(IST).minusMonths(11).atDay(1).atStartOfDay(IST).toInstant();
        Map<String, MonthlyCount> monthly = emptyMonths();
        for (Object[] r : loanRepository.monthlyVolumeSince(yearAgo)) {
            String key = String.format("%d-%02d", ((Number) r[0]).intValue(), ((Number) r[1]).intValue());
            monthly.computeIfPresent(key, (k, v) -> new MonthlyCount(k, ((Number) r[2]).longValue(),
                    ((Number) r[3]).longValue(), ((Number) r[4]).longValue()));
        }
        List<ProductAmount> byProduct = loanRepository.approvedAmountByProduct(LoanStatus.APPROVED).stream()
                .map(r -> new ProductAmount((String) r[0], (BigDecimal) r[1], ((Number) r[2]).longValue()))
                .toList();

        Map<String, Double> stageHours = new HashMap<>();
        loanRepository.averageHoursPerStage().forEach(r -> stageHours.put((String) r[0], ((Number) r[1]).doubleValue()));

        return assemble(counts, total, approvedThisMonth, avgSeconds == null ? 0 : avgSeconds / 3600.0,
                loanRepository.countBySlaBreachedTrueAndStatusIn(LoanStatus.IN_BANK_QUEUE),
                loanRepository.countAwaitingManager(stateMachine.managerThreshold()),
                new ArrayList<>(monthly.values()), byProduct, stageHours);
    }

    /** Original in-memory implementation: O(all rows) transferred and materialised on every call. */
    DashboardStatsDto baselineStats() {
        List<LoanApplication> all = loanRepository.findAll();
        Map<String, Long> counts = new LinkedHashMap<>();
        Arrays.stream(LoanStatus.values()).forEach(s -> counts.put(s.name(), 0L));
        all.forEach(a -> counts.merge(a.getStatus().name(), 1L, Long::sum));

        Instant monthStart = YearMonth.now(IST).atDay(1).atStartOfDay(IST).toInstant();
        BigDecimal approvedThisMonth = all.stream()
                .filter(a -> LoanStatus.APPROVED.contains(a.getStatus()) && a.getDecidedAt() != null && !a.getDecidedAt().isBefore(monthStart))
                .map(LoanApplication::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        double avgHours = all.stream().filter(a -> a.getDecidedAt() != null && a.getSubmittedAt() != null)
                .mapToDouble(a -> Duration.between(a.getSubmittedAt(), a.getDecidedAt()).toSeconds() / 3600.0)
                .average().orElse(0);

        Map<String, MonthlyCount> monthly = emptyMonths();
        all.stream().filter(a -> a.getStatus() != LoanStatus.DRAFT).forEach(a -> {
            String key = YearMonth.from(a.getCreatedAt().atZone(ZoneOffset.UTC)).toString();
            monthly.computeIfPresent(key, (k, v) -> new MonthlyCount(k, v.submitted() + 1,
                    v.approved() + (LoanStatus.APPROVED.contains(a.getStatus()) ? 1 : 0),
                    v.rejected() + (a.getStatus() == LoanStatus.REJECTED ? 1 : 0)));
        });
        List<ProductAmount> byProduct = all.stream()
                .filter(a -> LoanStatus.APPROVED.contains(a.getStatus()))
                .collect(Collectors.groupingBy(a -> a.getLoanProduct().getName())) // lazy load per product
                .entrySet().stream()
                .map(e -> new ProductAmount(e.getKey(), e.getValue().stream().map(LoanApplication::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add), e.getValue().size()))
                .sorted(Comparator.comparing(ProductAmount::amount).reversed())
                .toList();
        Map<String, Double> stageHours = new HashMap<>();
        loanRepository.averageHoursPerStage().forEach(r -> stageHours.put((String) r[0], ((Number) r[1]).doubleValue()));

        long breaches = all.stream().filter(a -> a.isSlaBreached() && LoanStatus.IN_BANK_QUEUE.contains(a.getStatus())).count();
        long awaitingManager = all.stream().filter(a -> a.getStatus() == LoanStatus.OFFICER_APPROVED
                && stateMachine.requiresManagerApproval(a.getAmount())).count();
        return assemble(counts, all.size(), approvedThisMonth, avgHours, breaches, awaitingManager,
                new ArrayList<>(monthly.values()), byProduct, stageHours);
    }

    @Transactional(readOnly = true)
    public List<StageDuration> stageDurations() {
        Map<String, Double> stageHours = new HashMap<>();
        loanRepository.averageHoursPerStage().forEach(r -> stageHours.put((String) r[0], ((Number) r[1]).doubleValue()));
        return toStageDurations(stageHours, slaService.policyHours());
    }

    private DashboardStatsDto assemble(Map<String, Long> counts, long total, BigDecimal approvedThisMonth, double avgHours,
                                       long breaches, long awaitingManager, List<MonthlyCount> monthly,
                                       List<ProductAmount> byProduct, Map<String, Double> stageHours) {
        long approved = LoanStatus.APPROVED.stream().mapToLong(s -> counts.getOrDefault(s.name(), 0L)).sum();
        long rejected = counts.getOrDefault(LoanStatus.REJECTED.name(), 0L);
        double approvalRate = approved + rejected == 0 ? 0 : round1(100.0 * approved / (approved + rejected));
        long inReview = counts.getOrDefault(LoanStatus.SUBMITTED.name(), 0L) + counts.getOrDefault(LoanStatus.UNDER_REVIEW.name(), 0L);
        return new DashboardStatsDto(total, counts, approvedThisMonth == null ? BigDecimal.ZERO : approvedThisMonth,
                approvalRate, round1(avgHours), breaches, awaitingManager, inReview, monthly, byProduct,
                toStageDurations(stageHours, slaService.policyHours()), slaService.workload(), Instant.now());
    }

    private List<StageDuration> toStageDurations(Map<String, Double> stageHours, Map<LoanStatus, Integer> policies) {
        return STAGES.stream()
                .map(s -> new StageDuration(s.name(), round1(stageHours.getOrDefault(s.name(), 0.0)), policies.get(s)))
                .toList();
    }

    private static Map<String, MonthlyCount> emptyMonths() {
        Map<String, MonthlyCount> months = new LinkedHashMap<>();
        YearMonth start = YearMonth.now(IST).minusMonths(11);
        for (int i = 0; i < 12; i++) {
            String key = start.plusMonths(i).toString();
            months.put(key, new MonthlyCount(key, 0, 0, 0));
        }
        return months;
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
