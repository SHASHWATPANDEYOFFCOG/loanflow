package com.loanflow.dto;

import com.loanflow.entity.Role;
import jakarta.validation.constraints.*;

public record CreateStaffRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 64) String password,
        @NotNull Role role) {
}
