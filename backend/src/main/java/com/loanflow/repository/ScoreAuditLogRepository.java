package com.loanflow.repository;

import com.loanflow.entity.ScoreAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScoreAuditLogRepository extends JpaRepository<ScoreAuditLog, Long> {

    @EntityGraph(attributePaths = {"application", "computedBy"})
    Page<ScoreAuditLog> findAllByOrderByComputedAtDescIdDesc(Pageable pageable);

    long countByApplicationId(Long applicationId);
}
