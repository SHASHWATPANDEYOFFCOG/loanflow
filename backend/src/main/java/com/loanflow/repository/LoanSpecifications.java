package com.loanflow.repository;

import com.loanflow.entity.LoanApplication;
import com.loanflow.entity.LoanStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Entity-based filter used only by the baseline (unoptimised) review queue. It returns full
 * entities whose lazy associations are then touched per row, which is the N+1 pattern
 * documented in PERFORMANCE.md.
 */
public final class LoanSpecifications {

    private LoanSpecifications() {
    }

    public static Specification<LoanApplication> from(LoanSearchCriteria c) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (c.statuses() != null && !c.statuses().isEmpty()) {
                p.add(root.get("status").in(c.statuses()));
            }
            if (c.excludeDrafts()) {
                p.add(cb.notEqual(root.get("status"), LoanStatus.DRAFT));
            }
            if (c.productId() != null) {
                p.add(cb.equal(root.get("loanProduct").get("id"), c.productId()));
            }
            if (c.minAmount() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("amount"), c.minAmount()));
            }
            if (c.maxAmount() != null) {
                p.add(cb.lessThanOrEqualTo(root.get("amount"), c.maxAmount()));
            }
            if (c.createdFrom() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("createdAt"), c.createdFrom()));
            }
            if (c.createdTo() != null) {
                p.add(cb.lessThan(root.get("createdAt"), c.createdTo()));
            }
            if (c.assignedOfficerId() != null) {
                p.add(cb.equal(root.get("assignedOfficer").get("id"), c.assignedOfficerId()));
            }
            if (Boolean.TRUE.equals(c.unassignedOnly())) {
                p.add(cb.isNull(root.get("assignedOfficer")));
            }
            if (c.slaBreached() != null) {
                p.add(cb.equal(root.get("slaBreached"), c.slaBreached()));
            }
            if (c.query() != null && !c.query().isBlank()) {
                p.add(cb.like(cb.lower(root.get("applicationNumber")), "%" + c.query().toLowerCase(Locale.ROOT) + "%"));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}
