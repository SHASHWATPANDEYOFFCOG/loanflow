package com.loanflow.dto;

import com.loanflow.entity.StatementSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

public record StatementSummaryDto(Long id, String fileName, StatementSource source, LocalDate periodFrom,
                                  LocalDate periodTo, int transactionCount, Instant uploadedAt,
                                  Map<String, BigDecimal> categoryTotals) {
}
