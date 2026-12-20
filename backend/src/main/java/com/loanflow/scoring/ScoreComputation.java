package com.loanflow.scoring;

import com.loanflow.dto.FactorDto;
import com.loanflow.entity.ScoreBand;

import java.util.List;

public record ScoreComputation(int score, ScoreBand band, List<FactorDto> factors) {
}
