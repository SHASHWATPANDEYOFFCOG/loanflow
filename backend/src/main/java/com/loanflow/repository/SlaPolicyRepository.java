package com.loanflow.repository;

import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.SlaPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, LoanStatus> {
}
