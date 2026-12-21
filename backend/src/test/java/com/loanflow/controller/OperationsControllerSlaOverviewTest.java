package com.loanflow.controller;

import com.loanflow.config.PerformanceMode;
import com.loanflow.dto.DashboardStatsDto;
import com.loanflow.dto.DashboardStatsDto.StageDuration;
import com.loanflow.dto.SlaOverviewDto;
import com.loanflow.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/** The SLA overview must not re-run the stage-duration window query when the dashboard aggregate is cached. */
class OperationsControllerSlaOverviewTest {

    private final DashboardService dashboardService = mock(DashboardService.class);
    private final SlaService slaService = mock(SlaService.class);
    private final PerformanceMode performanceMode = mock(PerformanceMode.class);
    private OperationsController controller;

    private final List<StageDuration> cached = List.of(new StageDuration("SUBMITTED", 5.0, 24));
    private final List<StageDuration> live = List.of(new StageDuration("SUBMITTED", 7.0, 24));

    @BeforeEach
    void setUp() {
        controller = new OperationsController(dashboardService, slaService, mock(ReviewQueueService.class),
                mock(FairScoreService.class), mock(NotificationService.class), mock(ProductService.class),
                mock(RejectionReasonService.class), performanceMode);
        when(dashboardService.stats()).thenReturn(statsWith(cached));
        when(dashboardService.stageDurations()).thenReturn(live);
        when(slaService.overview(anyList())).thenAnswer(inv -> new SlaOverviewDto(0, 0, 0, List.of(), inv.getArgument(0), List.of()));
    }

    @Test
    void optimisedModeReusesCachedDashboardStageDurations() {
        when(performanceMode.baseline()).thenReturn(false);

        SlaOverviewDto overview = controller.slaOverview();

        assertThat(overview.avgTimePerStage()).isEqualTo(cached);
        verify(dashboardService, never()).stageDurations();
    }

    @Test
    void baselineModeComputesStageDurationsEveryTime() {
        when(performanceMode.baseline()).thenReturn(true);

        SlaOverviewDto overview = controller.slaOverview();

        assertThat(overview.avgTimePerStage()).isEqualTo(live);
        verify(dashboardService, never()).stats();
    }

    private static DashboardStatsDto statsWith(List<StageDuration> durations) {
        return new DashboardStatsDto(0, Map.of(), BigDecimal.ZERO, 0, 0, 0, 0, 0, List.of(), List.of(),
                durations, List.of(), Instant.now());
    }
}
