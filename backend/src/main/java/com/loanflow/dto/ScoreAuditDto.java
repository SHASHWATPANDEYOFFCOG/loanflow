package com.loanflow.dto;

import com.loanflow.entity.ScoreBand;

import java.time.Instant;

public record ScoreAuditDto(Long id, Long applicationId, String applicationNumber, int score, ScoreBand band,
                            String modelVersion, String inputHash, String triggerSource, String computedBy,
                            Instant computedAt) {
}
