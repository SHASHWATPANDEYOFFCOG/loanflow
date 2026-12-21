package com.loanflow.controller;

import com.loanflow.config.PerformanceMode;
import com.loanflow.dto.*;
import com.loanflow.entity.LoanStatus;
import com.loanflow.repository.LoanSearchCriteria;
import com.loanflow.security.CurrentUser;
import com.loanflow.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.loanflow.config.CacheConfig.DASHBOARD_STATS;

/** Dashboard, SLA monitoring, FairScore simulation, notifications, products and reference data. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Operations")
public class OperationsController {

    private final DashboardService dashboardService;
    private final SlaService slaService;
    private final ReviewQueueService reviewQueueService;
    private final FairScoreService fairScoreService;
    private final NotificationService notificationService;
    private final ProductService productService;
    private final RejectionReasonService rejectionReasonService;
    private final PerformanceMode performanceMode;

    @GetMapping("/api/dashboard/stats")
    @Operation(summary = "Manager dashboard aggregates (Redis-cached for 5 minutes)")
    public DashboardStatsDto dashboard() {
        return dashboardService.stats();
    }

    @GetMapping("/api/sla/overview")
    @Operation(summary = "Live SLA counts and officer workload, plus average time per stage")
    public SlaOverviewDto slaOverview() {
        // Average time per stage is a window query over the whole status history. Reuse the copy in the
        // cached dashboard aggregate instead of re-running it on every poll; the SLA counts stay live.
        List<DashboardStatsDto.StageDuration> stageDurations = performanceMode.baseline()
                ? dashboardService.stageDurations()
                : dashboardService.stats().avgTimePerStage();
        return slaService.overview(stageDurations);
    }

    @GetMapping("/api/sla/applications")
    @Operation(summary = "Applications by SLA state: breached, due-soon (next 6 hours) or open")
    public PageResponse<LoanSummaryDto> slaApplications(@RequestParam(defaultValue = "breached") String filter,
                                                        @PageableDefault(size = 20) Pageable pageable) {
        Instant now = Instant.now();
        LoanSearchCriteria.LoanSearchCriteriaBuilder criteria = LoanSearchCriteria.builder()
                .statuses(slaService.policyHours().keySet());
        switch (filter) {
            case "breached" -> criteria.slaBreached(true);
            case "due-soon" -> criteria.slaBreached(false).slaDueFrom(now).slaDueTo(now.plus(Duration.ofHours(6)));
            default -> criteria.slaBreached(false);
        }
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("slaDueAt").ascending());
        return reviewQueueService.search(criteria.build(), sorted);
    }

    @PostMapping("/api/sla/check")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    @CacheEvict(value = DASHBOARD_STATS, allEntries = true)
    @Operation(summary = "Run the SLA breach check now instead of waiting for the 30-minute schedule")
    public SlaService.CheckResult runSlaCheck() {
        return slaService.checkBreaches(Instant.now());
    }

    @PostMapping("/api/fairscore/what-if")
    @Operation(summary = "Simulate amount/tenure/co-applicant changes (not persisted)")
    public WhatIfResponse whatIf(@Valid @RequestBody WhatIfRequest request) {
        return fairScoreService.whatIf(request, CurrentUser.get());
    }

    @GetMapping("/api/notifications")
    public PageResponse<NotificationDto> notifications(@PageableDefault(size = 20) Pageable pageable) {
        return notificationService.list(CurrentUser.get().id(), pageable);
    }

    @GetMapping("/api/notifications/unread-count")
    public Map<String, Long> unreadCount() {
        return Map.of("count", notificationService.unreadCount(CurrentUser.get().id()));
    }

    @PostMapping("/api/notifications/{id}/read")
    public NotificationDto markRead(@PathVariable Long id) {
        return notificationService.markRead(CurrentUser.get().id(), id);
    }

    @PostMapping("/api/notifications/read-all")
    public Map<String, Integer> markAllRead() {
        return Map.of("updated", notificationService.markAllRead(CurrentUser.get().id()));
    }

    @GetMapping("/api/products")
    @Operation(summary = "Active loan products (public, cached)")
    public List<LoanProductDto> products() {
        return productService.activeProducts();
    }

    @GetMapping("/api/rejection-reasons")
    public List<RejectionReasonDto> rejectionReasons() {
        return rejectionReasonService.all();
    }

    @GetMapping("/api/meta/statuses")
    public LoanStatus[] statuses() {
        return LoanStatus.values();
    }
}
