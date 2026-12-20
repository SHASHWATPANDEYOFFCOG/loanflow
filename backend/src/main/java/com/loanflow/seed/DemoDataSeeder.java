package com.loanflow.seed;

import com.loanflow.config.CacheConfig;
import com.loanflow.dto.TransitionRequest;
import com.loanflow.entity.*;
import com.loanflow.repository.*;
import com.loanflow.scoring.CashFlowSignals;
import com.loanflow.security.UserPrincipal;
import com.loanflow.service.EmiCalculator;
import com.loanflow.service.FairScoreService;
import com.loanflow.service.LoanWorkflowService;
import com.loanflow.service.SlaService;
import com.loanflow.workflow.WorkflowAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Seeds demo users (one per role), the three FairScore personas and ~140 historical applications
 * so dashboards, queues and SLA screens have realistic data on first start. Idempotent.
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "loanflow.seed", name = "demo-data", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

    public static final String DEMO_PASSWORD = "Password@123";
    private static final int BACKGROUND_APPLICATIONS = 140;

    private final UserRepository userRepository;
    private final LoanProductRepository productRepository;
    private final LoanApplicationRepository loanRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final RejectionReasonRepository rejectionReasonRepository;
    private final PasswordEncoder passwordEncoder;
    private final FairScoreService fairScoreService;
    private final LoanWorkflowService workflowService;
    private final SlaService slaService;
    private final EmiCalculator emiCalculator;
    private final TransactionTemplate tx;
    private final CacheManager cacheManager;

    @Override
    public void run(String... args) {
        if (userRepository.existsByEmailIgnoreCase("admin@loanflow.in")) {
            log.info("Demo data already present, skipping");
            return;
        }
        long start = System.currentTimeMillis();
        String hash = passwordEncoder.encode(DEMO_PASSWORD);
        Map<String, User> users = tx.execute(s -> createUsers(hash));
        tx.executeWithoutResult(s -> seedPersonas(users));
        tx.executeWithoutResult(s -> seedBackground(users));
        Cache stats = cacheManager.getCache(CacheConfig.DASHBOARD_STATS);
        if (stats != null) {
            stats.clear();
        }
        log.info("Demo data seeded in {} ms. Sign in with any demo email and password {}",
                System.currentTimeMillis() - start, DEMO_PASSWORD);
    }

    private Map<String, User> createUsers(String hash) {
        Map<String, User> users = new LinkedHashMap<>();
        Object[][] people = {
                {"admin", "Vikram Singh", Role.ADMIN, null, null},
                {"manager", "Anita Rao", Role.MANAGER, null, null},
                {"officer", "Neha Verma", Role.LOAN_OFFICER, null, null},
                {"officer2", "Rahul Mehta", Role.LOAN_OFFICER, null, null},
                {"priya", "Priya Sharma", Role.APPLICANT, 65000, "9845012345"},
                {"arjun", "Arjun Kumar", Role.APPLICANT, 22000, "9900123456"},
                {"karthik", "Karthik Iyer", Role.APPLICANT, 22000, "9789012345"},
        };
        for (Object[] p : people) {
            users.put((String) p[0], userRepository.save(User.builder()
                    .fullName((String) p[1]).email(p[0] + "@loanflow.in").password(hash).role((Role) p[2])
                    .monthlyIncome(p[3] == null ? null : BigDecimal.valueOf((Integer) p[3]))
                    .phone((String) p[4])
                    .enabled(true).createdAt(Instant.now().minus(Duration.ofDays(400))).build()));
        }
        String[] names = {"Meera Nair", "Rohan Gupta", "Sana Sheikh", "Aditya Rao", "Kavya Reddy", "Imran Khan",
                "Divya Pillai", "Siddharth Jain", "Ananya Bose", "Farhan Ali", "Pooja Patil", "Harsh Vardhan"};
        Random r = new Random(7);
        for (int i = 0; i < names.length; i++) {
            users.put("bg" + i, userRepository.save(User.builder()
                    .fullName(names[i]).email(names[i].toLowerCase(Locale.ROOT).replace(' ', '.') + "@example.com")
                    .password(hash).role(Role.APPLICANT)
                    .monthlyIncome(BigDecimal.valueOf(18000 + r.nextInt(18) * 6000L))
                    .enabled(true).createdAt(Instant.now().minus(Duration.ofDays(380))).build()));
        }
        return users;
    }

    // ------------------------------------------------------------------ personas

    private void seedPersonas(Map<String, User> users) {
        Map<String, LoanProduct> products = productsByName();
        User priya = users.get("priya");
        User karthik = users.get("karthik");
        User officer = users.get("officer");

        // Priya: salaried, steady income. Submitted and under review with an Excellent FairScore.
        LoanApplication priyaApp = draft(priya, products.get("Car Loan"), 800000, 60, EmploymentType.SALARIED,
                "Acme Technologies", "Buying a family car");
        analyse(priyaApp, "priya", StatementSource.ACCOUNT_AGGREGATOR, priya);
        workflowService.perform(priyaApp.getId(), WorkflowAction.SUBMIT, null, UserPrincipal.from(priya));
        workflowService.perform(priyaApp.getId(), WorkflowAction.PICK_UP,
                new TransitionRequest("Picked up for review", null), UserPrincipal.from(officer));

        // Arjun: gig worker. A draft waiting for his statement: the live demo.
        draft(users.get("arjun"), products.get("Personal Loan"), 100000, 24, EmploymentType.GIG_WORKER,
                "Swiggy (delivery partner)", "Buy an electric scooter for deliveries");

        // Karthik: irregular income, bounces, betting. Submitted, waiting for an officer.
        LoanApplication karthikApp = draft(karthik, products.get("Personal Loan"), 300000, 36,
                EmploymentType.FREELANCER, "Self-employed", "Start a mobile repair shop");
        analyse(karthikApp, "karthik", StatementSource.UPLOAD, karthik);
        workflowService.perform(karthikApp.getId(), WorkflowAction.SUBMIT, null, UserPrincipal.from(karthik));
    }

    private LoanApplication draft(User applicant, LoanProduct product, long amount, int tenure, EmploymentType type,
                                  String employer, String purpose) {
        LoanApplication app = new LoanApplication();
        app.setApplicationNumber(number(Instant.now()));
        app.setApplicant(applicant);
        app.setLoanProduct(product);
        app.setAmount(BigDecimal.valueOf(amount));
        app.setTenureMonths(tenure);
        app.setInterestRate(product.getInterestRate());
        app.setEmi(emiCalculator.emi(app.getAmount(), product.getInterestRate(), tenure));
        app.setEmploymentType(type);
        app.setEmployerName(employer);
        app.setPurpose(purpose);
        app.setStatus(LoanStatus.DRAFT);
        app.setRiskScore(riskScore(app.getEmi(), applicant.getMonthlyIncome(), app.getAmount(), tenure));
        loanRepository.save(app);
        historyRepository.save(ApplicationStatusHistory.builder().application(app).toStatus(LoanStatus.DRAFT)
                .changedBy(applicant).comment("Application started").changedAt(app.getCreatedAt()).build());
        return app;
    }

    private void analyse(LoanApplication app, String persona, StatementSource source, User actor) {
        try (InputStream in = new ClassPathResource("samples/" + persona + "_statement.csv").getInputStream()) {
            fairScoreService.analyse(app, in, persona + "_statement.csv", source, actor);
        } catch (IOException e) {
            throw new IllegalStateException("Missing sample statement for " + persona, e);
        }
    }

    // ------------------------------------------------------------------ background history

    private void seedBackground(Map<String, User> users) {
        Random r = new Random(42);
        List<LoanProduct> products = productRepository.findAllByOrderByIdAsc();
        List<User> applicants = users.entrySet().stream().filter(e -> e.getKey().startsWith("bg")).map(Map.Entry::getValue).toList();
        List<User> officers = List.of(users.get("officer"), users.get("officer2"));
        User manager = users.get("manager");
        List<String> reasons = rejectionReasonRepository.findAll().stream().map(RejectionReason::getCode).toList();
        Map<LoanStatus, Integer> sla = slaService.policyHours();
        Instant now = Instant.now();

        for (int i = 0; i < BACKGROUND_APPLICATIONS; i++) {
            User applicant = applicants.get(r.nextInt(applicants.size()));
            LoanProduct product = pickProduct(products, r);
            LoanStatus target = pickStatus(r);
            boolean positive = LoanStatus.APPROVED.contains(target) || (target != LoanStatus.REJECTED && r.nextDouble() < 0.7);
            double quality = positive ? 0.55 + r.nextDouble() * 0.45 : r.nextDouble() * 0.5;

            BigDecimal income = applicant.getMonthlyIncome().multiply(BigDecimal.valueOf(0.9 + r.nextDouble() * 0.2))
                    .setScale(2, RoundingMode.HALF_UP);
            int tenure = pickTenure(product, r);
            BigDecimal amount = pickAmount(product, r);
            BigDecimal emi = emiCalculator.emi(amount, product.getInterestRate(), tenure);
            if (positive) { // keep approved loans affordable
                while (emi.compareTo(income.multiply(BigDecimal.valueOf(0.45))) > 0 && amount.compareTo(product.getMinAmount()) > 0) {
                    amount = amount.multiply(BigDecimal.valueOf(0.8)).divide(BigDecimal.valueOf(10000), 0, RoundingMode.DOWN)
                            .multiply(BigDecimal.valueOf(10000)).max(product.getMinAmount());
                    emi = emiCalculator.emi(amount, product.getInterestRate(), tenure);
                }
            }

            boolean needsManager = amount.compareTo(BigDecimal.valueOf(1_000_000)) > 0;
            if (target == LoanStatus.MANAGER_APPROVED && !needsManager) {
                target = LoanStatus.OFFICER_APPROVED;
            }
            List<Step> steps = timeline(target, needsManager, r);
            long totalHours = steps.stream().mapToLong(Step::afterHours).sum();
            boolean inFlight = LoanStatus.IN_BANK_QUEUE.contains(target) || target == LoanStatus.MORE_INFO_REQUIRED;
            Instant created = inFlight
                    ? now.minus(Duration.ofHours(totalHours + 2 + r.nextInt(r.nextDouble() < 0.35 ? 70 : 20)))
                    : now.minus(Duration.ofDays(3 + r.nextInt(355))).minus(Duration.ofHours(totalHours));

            LoanApplication app = new LoanApplication();
            app.setApplicationNumber(number(created));
            app.setApplicant(applicant);
            app.setLoanProduct(product);
            app.setAmount(amount);
            app.setTenureMonths(tenure);
            app.setInterestRate(product.getInterestRate());
            app.setEmi(emi);
            app.setEmploymentType(EmploymentType.values()[r.nextInt(EmploymentType.values().length)]);
            app.setPurpose("Personal requirement");
            app.setStatus(target);
            app.setCreatedAt(created);
            app.setUpdatedAt(created);
            app.setStatusChangedAt(created);
            app.setRiskScore(riskScore(emi, income, amount, tenure));
            loanRepository.save(app);

            User officer = officers.get(r.nextInt(officers.size()));
            List<ApplicationStatusHistory> history = new ArrayList<>();
            history.add(ApplicationStatusHistory.builder().application(app).toStatus(LoanStatus.DRAFT)
                    .changedBy(applicant).comment("Application started").changedAt(created).build());
            Instant at = created;
            LoanStatus from = LoanStatus.DRAFT;
            for (Step step : steps) {
                at = at.plus(Duration.ofHours(step.afterHours()));
                User by = switch (step.status()) {
                    case SUBMITTED -> applicant;
                    case MANAGER_APPROVED, DISBURSED -> manager;
                    default -> officer;
                };
                history.add(ApplicationStatusHistory.builder().application(app).fromStatus(from).toStatus(step.status())
                        .changedBy(by).comment(comment(step.status())).changedAt(at).build());
                if (step.status() == LoanStatus.SUBMITTED && app.getSubmittedAt() == null) {
                    app.setSubmittedAt(at);
                    app.setExpectedDecisionAt(at.plus(Duration.ofHours(72)));
                }
                if (step.status() == LoanStatus.UNDER_REVIEW) {
                    app.setAssignedOfficer(officer);
                }
                if (step.status() == LoanStatus.REJECTED || step.status() == LoanStatus.MANAGER_APPROVED
                        || (step.status() == LoanStatus.OFFICER_APPROVED && amount.compareTo(BigDecimal.valueOf(1_000_000)) <= 0)) {
                    app.setDecidedAt(at);
                }
                from = step.status();
            }
            historyRepository.saveAll(history);

            app.setStatusChangedAt(at);
            app.setUpdatedAt(at);
            if (target == LoanStatus.REJECTED) {
                app.setRejectionReasonCode(reasons.get(r.nextInt(reasons.size())));
            }
            Integer budget = sla.get(target);
            if (budget != null) {
                app.setSlaDueAt(at.plus(Duration.ofHours(budget)));
                app.setSlaBreached(app.getSlaDueAt().isBefore(now));
            }
            if (target == LoanStatus.MORE_INFO_REQUIRED) {
                app.setExpectedDecisionAt(null);
            }
            if (target != LoanStatus.DRAFT && r.nextDouble() < 0.85) {
                fairScoreService.score(app, syntheticSignals(income, quality, r), null, "SEED");
            }
            loanRepository.save(app);
        }
    }

    private static List<Step> timeline(LoanStatus target, boolean needsManager, Random r) {
        List<Step> steps = new ArrayList<>();
        if (target == LoanStatus.DRAFT) {
            return steps;
        }
        steps.add(new Step(LoanStatus.SUBMITTED, 1 + r.nextInt(6)));
        if (target == LoanStatus.SUBMITTED) {
            return steps;
        }
        steps.add(new Step(LoanStatus.UNDER_REVIEW, 2 + r.nextInt(30)));
        if (target == LoanStatus.UNDER_REVIEW) {
            return steps;
        }
        if (target == LoanStatus.MORE_INFO_REQUIRED) {
            steps.add(new Step(LoanStatus.MORE_INFO_REQUIRED, 4 + r.nextInt(30)));
            return steps;
        }
        if (r.nextDouble() < 0.2) { // some went through a round of questions first
            steps.add(new Step(LoanStatus.MORE_INFO_REQUIRED, 4 + r.nextInt(24)));
            steps.add(new Step(LoanStatus.SUBMITTED, 6 + r.nextInt(48)));
            steps.add(new Step(LoanStatus.UNDER_REVIEW, 1 + r.nextInt(6)));
        }
        if (target == LoanStatus.REJECTED) {
            steps.add(new Step(LoanStatus.REJECTED, 4 + r.nextInt(50)));
            return steps;
        }
        steps.add(new Step(LoanStatus.OFFICER_APPROVED, 4 + r.nextInt(50)));
        if (target == LoanStatus.OFFICER_APPROVED) {
            return steps;
        }
        if (needsManager) {
            steps.add(new Step(LoanStatus.MANAGER_APPROVED, 3 + r.nextInt(30)));
        }
        if (target == LoanStatus.MANAGER_APPROVED) {
            return steps;
        }
        steps.add(new Step(LoanStatus.DISBURSED, 12 + r.nextInt(48)));
        return steps;
    }

    private static CashFlowSignals syntheticSignals(BigDecimal income, double q, Random r) {
        double cv = Math.max(0.02, 0.05 + (1 - q) * 0.6 + (r.nextDouble() - 0.5) * 0.1);
        int incomeMonths = q > 0.45 ? 6 : 4 + r.nextInt(2);
        int billMonths = Math.max(1, Math.min(6, (int) Math.round(2 + q * 4 + (r.nextDouble() - 0.5))));
        double savings = -0.1 + q * 0.42 + (r.nextDouble() - 0.5) * 0.06;
        double emiBurden = Math.max(0, (1 - q) * 0.3 + (r.nextDouble() - 0.5) * 0.08);
        int bounces = q > 0.6 ? 0 : r.nextInt(5);
        double risky = q > 0.7 ? 0 : (1 - q) * 0.08 * r.nextDouble();
        BigDecimal emi = income.multiply(BigDecimal.valueOf(emiBurden)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal spend = income.multiply(BigDecimal.valueOf(1 - savings)).setScale(2, RoundingMode.HALF_UP);
        return new CashFlowSignals(income, spend, emi, round(cv), incomeMonths, 6, billMonths, round(savings),
                round(emiBurden), bounces, round(risky), List.of());
    }

    private static double round(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private static LoanStatus pickStatus(Random r) {
        double x = r.nextDouble();
        if (x < 0.03) return LoanStatus.DRAFT;
        if (x < 0.13) return LoanStatus.SUBMITTED;
        if (x < 0.25) return LoanStatus.UNDER_REVIEW;
        if (x < 0.30) return LoanStatus.MORE_INFO_REQUIRED;
        if (x < 0.36) return LoanStatus.OFFICER_APPROVED;
        if (x < 0.40) return LoanStatus.MANAGER_APPROVED;
        if (x < 0.75) return LoanStatus.DISBURSED;
        return LoanStatus.REJECTED;
    }

    private static LoanProduct pickProduct(List<LoanProduct> products, Random r) {
        double x = r.nextDouble();
        String name = x < 0.4 ? "Personal Loan" : x < 0.65 ? "Car Loan" : x < 0.8 ? "Home Loan" : "Education Loan";
        return products.stream().filter(p -> p.getName().equals(name)).findFirst().orElse(products.get(0));
    }

    private static int pickTenure(LoanProduct p, Random r) {
        int steps = (p.getMaxTenureMonths() - p.getMinTenureMonths()) / 12;
        return Math.min(p.getMaxTenureMonths(), p.getMinTenureMonths() + 12 * r.nextInt(Math.max(1, steps + 1)));
    }

    private static BigDecimal pickAmount(LoanProduct p, Random r) {
        double min = p.getMinAmount().doubleValue();
        double max = Math.min(p.getMaxAmount().doubleValue(), min * 12);
        double value = min + Math.pow(r.nextDouble(), 1.6) * (max - min);
        return BigDecimal.valueOf(Math.round(value / 10000) * 10000L).max(p.getMinAmount());
    }

    private int riskScore(BigDecimal emi, BigDecimal income, BigDecimal amount, int tenure) {
        if (income == null || income.signum() == 0) {
            return 80;
        }
        double ratioPart = Math.min(1.0, emi.doubleValue() / income.doubleValue() / 0.6) * 60;
        double amountPart = Math.min(1.0, amount.doubleValue() / (income.doubleValue() * 60)) * 25;
        return (int) Math.round(ratioPart + amountPart + Math.min(1.0, tenure / 360.0) * 15);
    }

    private String number(Instant createdAt) {
        return String.format("LN-%d-%06d", createdAt.atZone(ZoneOffset.UTC).getYear(), loanRepository.nextApplicationNumber());
    }

    private Map<String, LoanProduct> productsByName() {
        Map<String, LoanProduct> map = new HashMap<>();
        productRepository.findAll().forEach(p -> map.put(p.getName(), p));
        return map;
    }

    private static String comment(LoanStatus status) {
        return switch (status) {
            case SUBMITTED -> "Application submitted";
            case UNDER_REVIEW -> "Picked up for review";
            case MORE_INFO_REQUIRED -> "Please upload the latest salary slip or income proof";
            case OFFICER_APPROVED -> "Income verified, FairScore and documents in order";
            case MANAGER_APPROVED -> "Approved within delegated authority";
            case DISBURSED -> "Amount disbursed to the applicant's account";
            case REJECTED -> "Declined after review of cash-flow and repayment capacity";
            default -> "Status updated";
        };
    }

    private record Step(LoanStatus status, long afterHours) {}
}
