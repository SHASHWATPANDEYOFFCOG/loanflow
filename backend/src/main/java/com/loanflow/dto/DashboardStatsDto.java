package com.loanflow.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record DashboardStatsDto(
        long totalApplications,
        Map<String, Long> countsByStatus,
        BigDecimal approvedAmountThisMonth,
        double approvalRate,
        double avgProcessingHours,
        long slaBreaches,
        long pendingManagerApprovals,
        long inReview,
        List<MonthlyCount> applicationsPerMonth,
        List<ProductAmount> amountByProduct,
        List<StageDuration> avgTimePerStage,
        List<OfficerWorkload> officerWorkload,
        Instant generatedAt) implements Serializable {

    public record MonthlyCount(String month, long submitted, long approved, long rejected) implements Serializable {}

    public record ProductAmount(String product, BigDecimal amount, long count) implements Serializable {}

    public record StageDuration(String status, double avgHours, Integer slaHours) implements Serializable {}

    public record OfficerWorkload(Long officerId, String name, long active, long breached) implements Serializable {}
}
