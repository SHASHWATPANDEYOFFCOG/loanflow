package com.loanflow.dto;

import java.util.List;

public record SlaOverviewDto(long breached, long dueSoon, long onTrack, List<SlaPolicyDto> policies,
                             List<DashboardStatsDto.StageDuration> avgTimePerStage,
                             List<DashboardStatsDto.OfficerWorkload> officerWorkload) {

    public record SlaPolicyDto(String status, int maxHours) {}
}
