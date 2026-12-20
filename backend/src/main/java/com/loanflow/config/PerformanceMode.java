package com.loanflow.config;

import org.springframework.stereotype.Component;

/** Exposes the baseline flag to SpEL (e.g. {@code @Cacheable(condition = "!@performanceMode.baseline()")}). */
@Component("performanceMode")
public class PerformanceMode {

    private final boolean baseline;

    public PerformanceMode(LoanFlowProperties properties) {
        this.baseline = properties.performance() != null && properties.performance().baselineMode();
    }

    public boolean baseline() {
        return baseline;
    }
}
