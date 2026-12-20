package com.loanflow.dto;

import com.loanflow.entity.Role;

import java.math.BigDecimal;
import java.time.Instant;

public record UserDto(Long id, String fullName, String email, Role role, BigDecimal monthlyIncome, String phone,
                      boolean enabled, Instant createdAt) {
}
