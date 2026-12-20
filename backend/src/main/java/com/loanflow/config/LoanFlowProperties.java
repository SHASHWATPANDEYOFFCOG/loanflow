package com.loanflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.List;

@ConfigurationProperties(prefix = "loanflow")
public record LoanFlowProperties(
        Jwt jwt,
        Cors cors,
        Storage storage,
        Mail mail,
        Workflow workflow,
        Eligibility eligibility,
        Performance performance,
        Cache cache,
        Sla sla,
        Seed seed) {

    public record Jwt(String secret, long expirationMinutes) {}

    public record Cors(List<String> allowedOrigins) {}

    public record Storage(String path, long maxFileSizeBytes) {}

    public record Mail(boolean enabled, String from) {}

    public record Workflow(BigDecimal managerApprovalThreshold) {}

    public record Eligibility(BigDecimal maxEmiToIncomeRatio) {}

    public record Performance(boolean baselineMode) {}

    public record Cache(long ttlMinutes) {}

    public record Sla(boolean schedulerEnabled, String cron) {}

    public record Seed(boolean demoData, int performanceRecords) {}
}
