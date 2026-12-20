package com.loanflow.repository;

import com.loanflow.entity.ApplicationStatusHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApplicationStatusHistoryRepository extends JpaRepository<ApplicationStatusHistory, Long> {

    @EntityGraph(attributePaths = {"changedBy"})
    List<ApplicationStatusHistory> findByApplicationIdOrderByChangedAtAscIdAsc(Long applicationId);

    @EntityGraph(attributePaths = {"changedBy", "application"})
    Page<ApplicationStatusHistory> findAllByOrderByChangedAtDescIdDesc(Pageable pageable);
}
