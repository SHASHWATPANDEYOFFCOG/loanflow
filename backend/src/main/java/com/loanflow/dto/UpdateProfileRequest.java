package com.loanflow.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record UpdateProfileRequest(
        @NotBlank @Size(max = 120) String fullName,
        @Pattern(regexp = "^$|^[6-9]\\d{9}$", message = "Enter a valid 10-digit mobile number") String phone,
        @NotNull @DecimalMin("0.0") @Digits(integer = 13, fraction = 2) BigDecimal monthlyIncome) {
}
