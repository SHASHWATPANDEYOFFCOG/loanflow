package com.loanflow.dto;

import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.Role;

import java.time.Instant;

public record StatusHistoryDto(Long id, Long applicationId, String applicationNumber, LoanStatus fromStatus,
                               LoanStatus toStatus, String changedByName, Role changedByRole, String comment,
                               Instant changedAt) {
}
