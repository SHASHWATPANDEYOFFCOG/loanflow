package com.loanflow.repository;

import com.loanflow.entity.FairScoreResult;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FairScoreResultRepository extends JpaRepository<FairScoreResult, Long> {

    @Query("""
            select f from FairScoreResult f join fetch f.application a
            where a.applicant.id = :applicantId and a.fairScoreResult = f
            order by f.computedAt desc
            """)
    List<FairScoreResult> findLatestForApplicant(@Param("applicantId") Long applicantId, Pageable pageable);
}
