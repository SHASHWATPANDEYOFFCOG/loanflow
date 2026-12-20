package com.loanflow.repository;

import com.loanflow.entity.RejectionReason;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RejectionReasonRepository extends JpaRepository<RejectionReason, String> {
}
