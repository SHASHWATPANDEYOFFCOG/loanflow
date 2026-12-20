package com.loanflow.repository;

import com.loanflow.entity.BankStatement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BankStatementRepository extends JpaRepository<BankStatement, Long> {

    Optional<BankStatement> findFirstByApplicationIdOrderByUploadedAtDescIdDesc(Long applicationId);
}
