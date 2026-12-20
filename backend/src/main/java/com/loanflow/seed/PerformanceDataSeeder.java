package com.loanflow.seed;

import com.loanflow.config.CacheConfig;
import com.loanflow.config.LoanFlowProperties;
import com.loanflow.entity.LoanStatus;
import com.loanflow.service.EmiCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Bulk-loads the performance dataset (default 50,000 applications) with JDBC batch inserts plus
 * set-based INSERT ... SELECT for history. Runs only with the {@code seed} profile and is idempotent.
 */
@Slf4j
@Component
@Profile("seed")
@Order(2)
@RequiredArgsConstructor
public class PerformanceDataSeeder implements CommandLineRunner {

    static final String PREFIX = "LN-PF-";
    private static final int BATCH = 1000;
    private static final int APPLICANTS = 300;

    private final JdbcTemplate jdbc;
    private final LoanFlowProperties properties;
    private final EmiCalculator emiCalculator;
    private final PasswordEncoder passwordEncoder;
    private final CacheManager cacheManager;

    @Override
    public void run(String... args) {
        int target = properties.seed().performanceRecords();
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM loan_applications WHERE application_number LIKE ?", Integer.class, PREFIX + "%");
        if (existing != null && existing >= target) {
            log.info("Performance dataset already present ({} rows)", existing);
            return;
        }
        long start = System.currentTimeMillis();
        List<Long> applicants = ensureApplicants();
        List<Long> officers = jdbc.queryForList("SELECT id FROM users WHERE role = 'LOAN_OFFICER'", Long.class);
        List<Map<String, Object>> products = jdbc.queryForList(
                "SELECT id, interest_rate, min_amount, max_amount, min_tenure_months, max_tenure_months FROM loan_products");

        Random r = new Random(2026);
        Instant now = Instant.now();
        int from = existing == null ? 0 : existing;
        List<Object[]> batch = new ArrayList<>(BATCH);
        for (int i = from; i < target; i++) {
            Map<String, Object> p = products.get(r.nextInt(products.size()));
            BigDecimal rate = (BigDecimal) p.get("interest_rate");
            double min = ((BigDecimal) p.get("min_amount")).doubleValue();
            double max = Math.min(((BigDecimal) p.get("max_amount")).doubleValue(), min * 15);
            BigDecimal amount = BigDecimal.valueOf(Math.round((min + r.nextDouble() * (max - min)) / 10000) * 10000L)
                    .max((BigDecimal) p.get("min_amount"));
            int minT = ((Number) p.get("min_tenure_months")).intValue();
            int maxT = ((Number) p.get("max_tenure_months")).intValue();
            int tenure = minT + r.nextInt((maxT - minT) / 12 + 1) * 12;
            tenure = Math.min(tenure, maxT);

            LoanStatus status = pick(r);
            Instant created = now.minus(Duration.ofMinutes(r.nextInt(730 * 24 * 60)));
            Instant submitted = status == LoanStatus.DRAFT ? null : created.plus(Duration.ofHours(1 + r.nextInt(6)));
            boolean decided = status == LoanStatus.REJECTED || status == LoanStatus.DISBURSED || status == LoanStatus.MANAGER_APPROVED;
            Instant decidedAt = decided ? submitted.plus(Duration.ofHours(6 + r.nextInt(120))) : null;
            Instant changed = decidedAt != null ? decidedAt : submitted != null ? submitted : created;
            boolean assigned = status != LoanStatus.DRAFT && status != LoanStatus.SUBMITTED;
            Long officer = assigned && !officers.isEmpty() ? officers.get(r.nextInt(officers.size())) : null;

            batch.add(new Object[]{
                    PREFIX + String.format("%08d", i + 1), applicants.get(r.nextInt(applicants.size())), p.get("id"), amount,
                    tenure, rate, emiCalculator.emi(amount, rate, tenure), "Performance test record", status.name(),
                    r.nextInt(101), officer, ts(changed), ts(submitted), ts(decidedAt), ts(created), ts(changed)});
            if (batch.size() == BATCH) {
                flush(batch);
            }
        }
        flush(batch);

        // History in two set-based statements instead of 50k+ round trips.
        jdbc.update("""
                INSERT INTO application_status_history (application_id, from_status, to_status, comment, changed_at)
                SELECT id, 'DRAFT', 'SUBMITTED', 'Seeded', submitted_at FROM loan_applications
                WHERE application_number LIKE ? AND submitted_at IS NOT NULL
                  AND NOT EXISTS (SELECT 1 FROM application_status_history h WHERE h.application_id = loan_applications.id)
                """, PREFIX + "%");
        jdbc.update("""
                INSERT INTO application_status_history (application_id, from_status, to_status, comment, changed_at)
                SELECT id, 'SUBMITTED', status, 'Seeded', status_changed_at FROM loan_applications
                WHERE application_number LIKE ? AND status NOT IN ('DRAFT', 'SUBMITTED')
                  AND (SELECT COUNT(*) FROM application_status_history h WHERE h.application_id = loan_applications.id) = 1
                """, PREFIX + "%");

        Cache stats = cacheManager.getCache(CacheConfig.DASHBOARD_STATS);
        if (stats != null) {
            stats.clear();
        }
        log.info("Seeded {} performance applications in {} ms", target - from, System.currentTimeMillis() - start);
    }

    private void flush(List<Object[]> batch) {
        if (batch.isEmpty()) {
            return;
        }
        jdbc.batchUpdate("""
                INSERT INTO loan_applications (application_number, applicant_id, loan_product_id, amount, tenure_months,
                    interest_rate, emi, purpose, status, risk_score, assigned_officer_id, status_changed_at, submitted_at,
                    decided_at, created_at, updated_at, version, sla_breached, sla_escalated)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, FALSE, FALSE)
                """, batch);
        batch.clear();
    }

    private List<Long> ensureApplicants() {
        List<Long> ids = jdbc.queryForList("SELECT id FROM users WHERE email LIKE 'perf.applicant%'", Long.class);
        if (ids.size() >= APPLICANTS) {
            return ids;
        }
        String hash = passwordEncoder.encode("Password@123");
        List<Object[]> rows = new ArrayList<>();
        for (int i = ids.size(); i < APPLICANTS; i++) {
            rows.add(new Object[]{"Perf Applicant " + (i + 1), "perf.applicant" + (i + 1) + "@loanflow.test", hash,
                    BigDecimal.valueOf(20000 + (i % 20) * 5000L), ts(Instant.now())});
        }
        jdbc.batchUpdate("INSERT INTO users (full_name, email, password, role, monthly_income, enabled, created_at) "
                + "VALUES (?, ?, ?, 'APPLICANT', ?, TRUE, ?)", rows);
        return jdbc.queryForList("SELECT id FROM users WHERE email LIKE 'perf.applicant%'", Long.class);
    }

    private static LoanStatus pick(Random r) {
        double x = r.nextDouble();
        if (x < 0.04) return LoanStatus.DRAFT;
        if (x < 0.14) return LoanStatus.SUBMITTED;
        if (x < 0.26) return LoanStatus.UNDER_REVIEW;
        if (x < 0.30) return LoanStatus.MORE_INFO_REQUIRED;
        if (x < 0.36) return LoanStatus.OFFICER_APPROVED;
        if (x < 0.40) return LoanStatus.MANAGER_APPROVED;
        if (x < 0.75) return LoanStatus.DISBURSED;
        return LoanStatus.REJECTED;
    }

    private static OffsetDateTime ts(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
