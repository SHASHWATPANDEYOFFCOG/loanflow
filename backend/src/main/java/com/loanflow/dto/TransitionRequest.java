package com.loanflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TransitionRequest(
        @NotBlank(message = "A comment is required for every decision") @Size(max = 1000) String comment,
        @Size(max = 40) String reasonCode) {
}
