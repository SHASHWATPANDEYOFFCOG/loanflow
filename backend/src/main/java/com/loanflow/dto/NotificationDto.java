package com.loanflow.dto;

import java.time.Instant;

public record NotificationDto(Long id, String title, String message, Long applicationId, boolean read, Instant createdAt) {
}
