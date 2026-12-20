package com.loanflow.dto;

import com.loanflow.entity.ScoreBand;
import com.loanflow.scoring.CashFlowSignals;

import java.time.Instant;
import java.util.List;

public record FairScoreDto(
        int score,
        ScoreBand band,
        int neutralScore,
        String modelVersion,
        String inputHash,
        Instant computedAt,
        String summary,
        String recommendation,
        List<FactorDto> factors,
        List<FactorDto> topPositive,
        List<FactorDto> topNegative,
        CashFlowSignals signals,
        List<String> excludedAttributes) {
}
