package com.loanflow.repository;

import com.loanflow.entity.StatementTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StatementTransactionRepository extends JpaRepository<StatementTransaction, Long> {

    List<StatementTransaction> findByStatementIdOrderByDateAscIdAsc(Long statementId);

    @Query("select t.category, sum(t.amount) from StatementTransaction t where t.statement.id = :id group by t.category")
    List<Object[]> totalsByCategory(@Param("id") Long statementId);
}
