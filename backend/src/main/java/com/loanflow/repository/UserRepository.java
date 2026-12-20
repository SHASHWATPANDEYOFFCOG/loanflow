package com.loanflow.repository;

import com.loanflow.entity.Role;
import com.loanflow.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByRoleAndEnabledTrue(Role role);

    long countByRole(Role role);

    /**
     * Active workload per enabled officer, least loaded first. One grouped query instead of
     * one count query per officer.
     */
    @Query("""
            select u.id, u.fullName, count(a.id),
                   coalesce(sum(case when a.slaBreached = true then 1 else 0 end), 0)
            from User u
            left join LoanApplication a on a.assignedOfficer = u and a.status in :activeStatuses
            where u.role = com.loanflow.entity.Role.LOAN_OFFICER and u.enabled = true
            group by u.id, u.fullName
            order by count(a.id) asc, u.id asc
            """)
    List<Object[]> officerWorkload(@Param("activeStatuses") Collection<com.loanflow.entity.LoanStatus> activeStatuses);
}
