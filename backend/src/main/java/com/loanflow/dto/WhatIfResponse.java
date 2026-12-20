package com.loanflow.dto;

import com.loanflow.entity.ScoreBand;

import java.math.BigDecimal;

public record WhatIfResponse(BigDecimal emi, BigDecimal totalInterest, BigDecimal totalPayment, BigDecimal monthlyIncome,
                             BigDecimal maxAllowedEmi, BigDecimal emiToIncomeRatio, boolean eligible, Integer score,
                             ScoreBand band, Integer scoreDelta) {
}
