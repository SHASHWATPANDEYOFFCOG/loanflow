package com.loanflow.dto;

import java.math.BigDecimal;

public record ApplicantDto(Long id, String fullName, String email, String phone, BigDecimal monthlyIncome) {
}
