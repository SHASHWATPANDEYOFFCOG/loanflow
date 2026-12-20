package com.loanflow.dto;

import com.loanflow.entity.ScoreBand;

import java.math.BigDecimal;

/**
 * @param type MAX_AMOUNT, MIN_TENURE or CO_APPLICANT
 */
public record PathToYesOption(String type, String title, String description, boolean available, BigDecimal amount,
                              int tenureMonths, BigDecimal coApplicantIncome, BigDecimal emi,
                              BigDecimal emiToIncomeRatio, boolean eligible, Integer estimatedScore,
                              ScoreBand estimatedBand) {
}
