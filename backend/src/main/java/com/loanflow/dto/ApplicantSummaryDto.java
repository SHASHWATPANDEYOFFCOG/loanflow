package com.loanflow.dto;

import com.loanflow.entity.ScoreBand;

import java.math.BigDecimal;
import java.time.Instant;

public record ApplicantSummaryDto(long total, long drafts, long inProgress, long approved, long rejected,
                                  BigDecimal approvedAmount, Integer latestFairScore, ScoreBand latestBand,
                                  Long latestScoredApplicationId, Instant nextExpectedDecisionAt,
                                  String nextExpectedApplicationNumber) {
}
