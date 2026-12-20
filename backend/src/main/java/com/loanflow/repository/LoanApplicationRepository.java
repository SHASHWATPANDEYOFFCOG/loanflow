package com.loanflow.repository;

import com.loanflow.entity.LoanApplication;
import com.loanflow.entity.LoanStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LoanApplicationRepository extends JpaRepository<LoanApplication, Long>,
        JpaSpecificationExecutor<LoanApplication>, LoanSummaryQueryRepository {

    /** Detail view: everything the page needs in one query (fixes the lazy-load cascade on the detail screen). */
    @EntityGraph(attributePaths = {"applicant", "loanProduct", "assignedOfficer", "fairScoreResult"})
    Optional<LoanApplication> findWithDetailsById(Long id);

    @Query(value = "SELECT nextval('loan_application_number_seq')", nativeQuery = true)
    long nextApplicationNumber();

    // ---------- Dashboard aggregates: each is a single grouped query ----------

    @Query("select a.status, count(a) from LoanApplication a group by a.status")
    List<Object[]> countGroupedByStatus();

    @Query("""
            select coalesce(sum(a.amount), 0) from LoanApplication a
            where a.status in :approved and a.decidedAt >= :from
            """)
    BigDecimal sumApprovedAmountSince(@Param("approved") Collection<LoanStatus> approved, @Param("from") Instant from);

    @Query(value = """
            SELECT AVG(EXTRACT(EPOCH FROM decided_at) - EXTRACT(EPOCH FROM submitted_at))
            FROM loan_applications
            WHERE decided_at IS NOT NULL AND submitted_at IS NOT NULL
            """, nativeQuery = true)
    Double averageProcessingSeconds();

    @Query("""
            select year(a.createdAt), month(a.createdAt), count(a),
                   sum(case when a.status in (com.loanflow.entity.LoanStatus.OFFICER_APPROVED,
                                              com.loanflow.entity.LoanStatus.MANAGER_APPROVED,
                                              com.loanflow.entity.LoanStatus.DISBURSED) then 1 else 0 end),
                   sum(case when a.status = com.loanflow.entity.LoanStatus.REJECTED then 1 else 0 end)
            from LoanApplication a
            where a.createdAt >= :from and a.status <> com.loanflow.entity.LoanStatus.DRAFT
            group by year(a.createdAt), month(a.createdAt)
            order by year(a.createdAt), month(a.createdAt)
            """)
    List<Object[]> monthlyVolumeSince(@Param("from") Instant from);

    @Query("""
            select p.name, coalesce(sum(a.amount), 0), count(a)
            from LoanApplication a join a.loanProduct p
            where a.status in :approved
            group by p.name
            order by coalesce(sum(a.amount), 0) desc
            """)
    List<Object[]> approvedAmountByProduct(@Param("approved") Collection<LoanStatus> approved);

    @Query(value = """
            SELECT h.to_status, AVG(EXTRACT(EPOCH FROM h.next_at) - EXTRACT(EPOCH FROM h.changed_at)) / 3600.0
            FROM (
                SELECT to_status, changed_at,
                       LEAD(changed_at) OVER (PARTITION BY application_id ORDER BY changed_at, id) AS next_at
                FROM application_status_history
            ) h
            WHERE h.next_at IS NOT NULL
              AND h.to_status IN ('SUBMITTED', 'UNDER_REVIEW', 'MORE_INFO_REQUIRED', 'OFFICER_APPROVED', 'MANAGER_APPROVED')
            GROUP BY h.to_status
            """, nativeQuery = true)
    List<Object[]> averageHoursPerStage();

    long countByStatus(LoanStatus status);

    long countBySlaBreachedTrueAndStatusIn(Collection<LoanStatus> statuses);

    long countByStatusInAndSlaBreachedFalseAndSlaDueAtBetween(Collection<LoanStatus> statuses, Instant from, Instant to);

    long countByStatusInAndSlaBreachedFalse(Collection<LoanStatus> statuses);

    @Query("""
            select count(a) from LoanApplication a
            where a.status = com.loanflow.entity.LoanStatus.OFFICER_APPROVED and a.amount > :threshold
            """)
    long countAwaitingManager(@Param("threshold") BigDecimal threshold);

    // ---------- Applicant overview ----------

    @Query("""
            select a.status, count(a), coalesce(sum(a.amount), 0)
            from LoanApplication a where a.applicant.id = :applicantId group by a.status
            """)
    List<Object[]> applicantStatusSummary(@Param("applicantId") Long applicantId);

    Optional<LoanApplication> findFirstByApplicantIdAndStatusInAndExpectedDecisionAtNotNullOrderByExpectedDecisionAtAsc(
            Long applicantId, Collection<LoanStatus> statuses);

    // ---------- SLA monitoring ----------

    @EntityGraph(attributePaths = {"assignedOfficer", "applicant"})
    @Query("""
            select a from LoanApplication a
            where a.status in :statuses and a.slaDueAt is not null and a.slaDueAt < :now and a.slaBreached = false
            """)
    List<LoanApplication> findNewlyBreached(@Param("statuses") Collection<LoanStatus> statuses, @Param("now") Instant now);

    @EntityGraph(attributePaths = {"assignedOfficer", "applicant"})
    @Query("""
            select a from LoanApplication a
            where a.status in :statuses and a.slaBreached = true and a.slaEscalated = false
            """)
    List<LoanApplication> findBreachedNotEscalated(@Param("statuses") Collection<LoanStatus> statuses);

    // ---------- Baseline (unoptimised) access paths, kept for before/after measurement ----------

    List<LoanApplication> findAllByStatusIn(Collection<LoanStatus> statuses, Pageable pageable);
}
