package com.loanflow.repository;

import com.loanflow.dto.LoanSummaryDto;
import com.loanflow.entity.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the review-queue / my-applications list as a Criteria API constructor projection.
 * Joins are declared explicitly (inner for applicant/product, left for officer/score), so the
 * page is fetched in exactly one round trip and nothing is lazily loaded afterwards.
 */
public class LoanSummaryQueryRepositoryImpl implements LoanSummaryQueryRepository {

    /** API sort key → entity attribute. {@code fairScore} is handled separately (it lives on the score join). */
    public static final Map<String, String> SORTABLE = Map.of(
            "createdAt", "createdAt",
            "submittedAt", "submittedAt",
            "amount", "amount",
            "slaDueAt", "slaDueAt",
            "expectedDecisionAt", "expectedDecisionAt",
            "status", "status",
            "applicationNumber", "applicationNumber",
            "riskScore", "riskScore");

    @PersistenceContext
    private EntityManager em;

    @Override
    public Page<LoanSummaryDto> searchSummaries(LoanSearchCriteria criteria, Pageable pageable) {
        CriteriaBuilder cb = em.getCriteriaBuilder();

        CriteriaQuery<LoanSummaryDto> query = cb.createQuery(LoanSummaryDto.class);
        Root<LoanApplication> a = query.from(LoanApplication.class);
        Join<LoanApplication, User> applicant = a.join("applicant", JoinType.INNER);
        Join<LoanApplication, LoanProduct> product = a.join("loanProduct", JoinType.INNER);
        Join<LoanApplication, User> officer = a.join("assignedOfficer", JoinType.LEFT);
        Join<LoanApplication, FairScoreResult> score = a.join("fairScoreResult", JoinType.LEFT);

        query.select(cb.construct(LoanSummaryDto.class,
                a.get("id"), a.get("applicationNumber"), applicant.get("id"), applicant.get("fullName"),
                product.get("name"), a.get("amount"), a.get("tenureMonths"), a.get("emi"), a.get("status"),
                score.get("score"), score.get("band"), a.get("riskScore"), officer.get("id"), officer.get("fullName"),
                a.get("createdAt"), a.get("submittedAt"), a.get("expectedDecisionAt"), a.get("slaDueAt"),
                a.get("slaBreached")));
        query.where(predicates(cb, a, applicant, criteria).toArray(Predicate[]::new));
        query.orderBy(orders(cb, a, score, pageable.getSort()));

        List<LoanSummaryDto> content = em.createQuery(query)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

        return new PageImpl<>(content, pageable, count(cb, criteria, content.size(), pageable));
    }

    private long count(CriteriaBuilder cb, LoanSearchCriteria criteria, int pageContentSize, Pageable pageable) {
        if (pageable.getOffset() == 0 && pageContentSize < pageable.getPageSize()) {
            return pageContentSize; // first page is not full: no need for a count query
        }
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<LoanApplication> a = countQuery.from(LoanApplication.class);
        Join<LoanApplication, User> applicant = hasText(criteria.query()) ? a.join("applicant", JoinType.INNER) : null;
        countQuery.select(cb.count(a)).where(predicates(cb, a, applicant, criteria).toArray(Predicate[]::new));
        return em.createQuery(countQuery).getSingleResult();
    }

    private List<Predicate> predicates(CriteriaBuilder cb, Root<LoanApplication> a, Join<LoanApplication, User> applicant,
                                       LoanSearchCriteria c) {
        List<Predicate> p = new ArrayList<>();
        if (c.statuses() != null && !c.statuses().isEmpty()) {
            p.add(a.get("status").in(c.statuses()));
        }
        if (c.excludeDrafts()) {
            p.add(cb.notEqual(a.get("status"), LoanStatus.DRAFT));
        }
        if (c.productId() != null) {
            p.add(cb.equal(a.get("loanProduct").get("id"), c.productId()));
        }
        if (c.minAmount() != null) {
            p.add(cb.greaterThanOrEqualTo(a.get("amount"), c.minAmount()));
        }
        if (c.maxAmount() != null) {
            p.add(cb.lessThanOrEqualTo(a.get("amount"), c.maxAmount()));
        }
        if (c.createdFrom() != null) {
            p.add(cb.greaterThanOrEqualTo(a.get("createdAt"), c.createdFrom()));
        }
        if (c.createdTo() != null) {
            p.add(cb.lessThan(a.get("createdAt"), c.createdTo()));
        }
        if (c.applicantId() != null) {
            p.add(cb.equal(a.get("applicant").get("id"), c.applicantId()));
        }
        if (Boolean.TRUE.equals(c.unassignedOnly())) {
            p.add(cb.isNull(a.get("assignedOfficer")));
        } else if (c.assignedOfficerId() != null) {
            p.add(cb.equal(a.get("assignedOfficer").get("id"), c.assignedOfficerId()));
        }
        if (c.slaBreached() != null) {
            p.add(cb.equal(a.get("slaBreached"), c.slaBreached()));
        }
        if (c.slaDueFrom() != null) {
            p.add(cb.greaterThanOrEqualTo(a.get("slaDueAt"), c.slaDueFrom()));
        }
        if (c.slaDueTo() != null) {
            p.add(cb.lessThan(a.get("slaDueAt"), c.slaDueTo()));
        }
        if (hasText(c.query()) && applicant != null) {
            String like = "%" + c.query().trim().toLowerCase(Locale.ROOT) + "%";
            p.add(cb.or(
                    cb.like(cb.lower(a.get("applicationNumber")), like),
                    cb.like(cb.lower(applicant.get("fullName")), like)));
        }
        return p;
    }

    private List<Order> orders(CriteriaBuilder cb, Root<LoanApplication> a, Join<LoanApplication, FairScoreResult> score,
                               Sort sort) {
        List<Order> orders = new ArrayList<>();
        for (Sort.Order o : sort) {
            Expression<?> path;
            if ("fairScore".equals(o.getProperty())) {
                path = score.get("score");
            } else if (SORTABLE.containsKey(o.getProperty())) {
                path = a.get(SORTABLE.get(o.getProperty()));
            } else {
                continue;
            }
            orders.add(o.isAscending() ? cb.asc(path) : cb.desc(path));
        }
        if (orders.isEmpty()) {
            orders.add(cb.desc(a.get("createdAt")));
        }
        orders.add(cb.desc(a.get("id"))); // deterministic paging
        return orders;
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
