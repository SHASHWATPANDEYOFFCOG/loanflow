package com.loanflow.dto;

import java.math.BigDecimal;
import java.util.List;

public record PathToYesDto(boolean currentlyEligible, BigDecimal requestedAmount, int requestedTenureMonths,
                           BigDecimal currentEmi, BigDecimal monthlyIncome, BigDecimal maxAllowedEmi,
                           BigDecimal interestRate, List<PathToYesOption> options) {
}
