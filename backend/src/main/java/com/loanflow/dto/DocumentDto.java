package com.loanflow.dto;

import java.time.Instant;

public record DocumentDto(Long id, String fileName, String fileType, long fileSize, Instant uploadedAt) {
}
