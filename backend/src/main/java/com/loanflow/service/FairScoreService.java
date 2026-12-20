package com.loanflow.service;

import com.loanflow.config.LoanFlowProperties;
import com.loanflow.dto.EligibilityResponse;
import com.loanflow.dto.FactorDto;
import com.loanflow.dto.FairScoreDto;
import com.loanflow.dto.WhatIfRequest;
import com.loanflow.dto.WhatIfResponse;
import com.loanflow.entity.*;
import com.loanflow.exception.BusinessRuleException;
import com.loanflow.exception.FileTooLargeException;
import com.loanflow.exception.InvalidFileException;
import com.loanflow.exception.LoanNotFoundException;
import com.loanflow.exception.ResourceNotFoundException;
import com.loanflow.repository.*;
import com.loanflow.scoring.*;
import com.loanflow.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Orchestrates FairScore: statement → categoriser → signals → score → explanation, with every
 * official computation persisted and audited (who, when, model version, input hash).
 */
@Service
@RequiredArgsConstructor
public class FairScoreService {

    public static final Set<String> AA_PERSONAS = Set.of("priya", "arjun", "karthik");
    private static final int SNIFF_BYTES = 2048;

    private final StatementParser parser;
    private final TransactionCategorizer categorizer;
    private final CashFlowSignalCalculator calculator;
    private final FairScoreScorer scorer;
    private final FairScoreExplainer explainer;
    private final InputHasher hasher;
    private final ScoringProperties scoringProperties;
    private final LoanFlowProperties properties;
    private final BankStatementRepository statementRepository;
    private final StatementTransactionRepository transactionRepository;
    private final FairScoreResultRepository resultRepository;
    private final ScoreAuditLogRepository auditRepository;
    private final LoanApplicationRepository loanRepository;
    private final UserRepository userRepository;
    private final EligibilityService eligibilityService;
    private final EmiCalculator emiCalculator;
    private final FairScoreJson json;
    private final LoanAccessGuard guard;

    @Transactional
    public FairScoreDto uploadStatement(Long applicationId, MultipartFile file, UserPrincipal actor) {
        LoanApplication app = loadForStatement(applicationId, actor);
        validateCsv(file);
        try (InputStream in = file.getInputStream()) {
            FairScoreResult result = analyse(app, in, file.getOriginalFilename(), StatementSource.UPLOAD,
                    userRepository.getReferenceById(actor.id()));
            return toDto(result, app);
        } catch (IOException e) {
            throw new InvalidFileException("The uploaded file could not be read");
        }
    }

    /** Mock Account Aggregator: after the consent screen, loads a sample statement for the persona. */
    @Transactional
    public FairScoreDto fetchFromAccountAggregator(Long applicationId, String persona, UserPrincipal actor) {
        String key = persona == null ? "" : persona.toLowerCase(Locale.ROOT).trim();
        if (!AA_PERSONAS.contains(key)) {
            throw new BusinessRuleException("UNKNOWN_ACCOUNT", "No linked account found for '" + persona + "'");
        }
        LoanApplication app = loadForStatement(applicationId, actor);
        try (InputStream in = new ClassPathResource("samples/" + key + "_statement.csv").getInputStream()) {
            FairScoreResult result = analyse(app, in, "account-aggregator-" + key + ".csv",
                    StatementSource.ACCOUNT_AGGREGATOR, userRepository.getReferenceById(actor.id()));
            return toDto(result, app);
        } catch (IOException e) {
            throw new IllegalStateException("Sample statement for " + key + " is missing", e);
        }
    }

    @Transactional
    public FairScoreResult analyse(LoanApplication app, InputStream in, String fileName, StatementSource source, User actor) {
        List<ParsedTransaction> parsed = parser.parse(in);
        List<CategorizedTransaction> categorized = categorizer.categorizeAll(parsed);

        BankStatement statement = statementRepository.save(BankStatement.builder()
                .application(app)
                .fileName(fileName == null ? "statement.csv" : fileName)
                .source(source)
                .periodFrom(parsed.get(0).date())
                .periodTo(parsed.get(parsed.size() - 1).date())
                .transactionCount(parsed.size())
                .uploadedAt(Instant.now())
                .build());
        transactionRepository.saveAll(categorized.stream().map(t -> StatementTransaction.builder()
                .statement(statement)
                .date(t.date())
                .description(t.description().length() > 255 ? t.description().substring(0, 255) : t.description())
                .amount(t.amount())
                .direction(t.direction())
                .category(t.category())
                .balance(t.balance())
                .build()).toList());

        CashFlowSignals signals = calculator.compute(categorized);
        return score(app, signals, actor, source == StatementSource.UPLOAD ? "STATEMENT_UPLOAD" : "ACCOUNT_AGGREGATOR");
    }

    @Transactional
    public FairScoreResult score(LoanApplication app, CashFlowSignals signals, User actor, String trigger) {
        ScoringInput input = ScoringInput.of(signals, app.getEmi(), app.getCoApplicantIncome());
        ScoreComputation computation = scorer.score(input);
        String modelVersion = scoringProperties.modelVersion();
        String inputHash = hasher.hash(modelVersion, input);
        Instant now = Instant.now();

        FairScoreResult result = resultRepository.save(FairScoreResult.builder()
                .application(app)
                .score(computation.score())
                .band(computation.band())
                .factors(json.write(computation.factors()))
                .signals(json.write(signals))
                .modelVersion(modelVersion)
                .inputHash(inputHash)
                .computedAt(now)
                .build());
        app.setFairScoreResult(result);
        loanRepository.save(app);

        auditRepository.save(ScoreAuditLog.builder()
                .application(app)
                .score(computation.score())
                .band(computation.band())
                .modelVersion(modelVersion)
                .inputHash(inputHash)
                .triggerSource(trigger)
                .computedBy(actor)
                .computedAt(now)
                .build());
        return result;
    }

    /** Re-scores with the stored signals when amount, tenure or co-applicant income change. */
    @Transactional
    public void rescoreIfAssessed(LoanApplication app, User actor) {
        if (app.getFairScoreResult() != null) {
            score(app, json.signals(app.getFairScoreResult()), actor, "APPLICATION_UPDATED");
        }
    }

    @Transactional(readOnly = true)
    public FairScoreDto get(Long applicationId, UserPrincipal actor) {
        LoanApplication app = loanRepository.findWithDetailsById(applicationId)
                .orElseThrow(() -> new LoanNotFoundException(applicationId));
        guard.requireView(app, actor);
        if (app.getFairScoreResult() == null) {
            throw new ResourceNotFoundException("FairScore for application", applicationId);
        }
        return toDto(app.getFairScoreResult(), app);
    }

    public FairScoreDto toDto(FairScoreResult r, LoanApplication app) {
        List<FactorDto> factors = json.factors(r);
        EligibilityResponse eligibility = eligibilityService.evaluate(app);
        return new FairScoreDto(
                r.getScore(),
                r.getBand(),
                FairScoreScorer.NEUTRAL_SCORE,
                r.getModelVersion(),
                r.getInputHash(),
                r.getComputedAt(),
                explainer.summary(r.getScore(), r.getBand(), factors),
                explainer.recommendation(r.getBand(), eligibility.eligible()),
                factors,
                explainer.topPositive(factors),
                explainer.topNegative(factors),
                json.signals(r),
                FairnessPolicy.EXCLUDED_ATTRIBUTES);
    }

    /** Simulation only: nothing is persisted or audited, so sliders can call it freely. */
    @Transactional(readOnly = true)
    public WhatIfResponse whatIf(WhatIfRequest request, UserPrincipal actor) {
        LoanApplication app = loanRepository.findWithDetailsById(request.applicationId())
                .orElseThrow(() -> new LoanNotFoundException(request.applicationId()));
        guard.requireView(app, actor);

        BigDecimal rate = app.getInterestRate();
        BigDecimal emi = emiCalculator.emi(request.amount(), rate, request.tenureMonths());
        BigDecimal totalPayment = emi.multiply(BigDecimal.valueOf(request.tenureMonths()));
        BigDecimal co = request.coApplicantIncome() == null ? BigDecimal.ZERO : request.coApplicantIncome();
        BigDecimal income = eligibilityService.applicantIncome(app).add(co);
        EligibilityResponse eligibility = eligibilityService.evaluateEmi(emi, request.amount(), request.tenureMonths(), income);

        Integer score = null;
        ScoreBand band = null;
        Integer delta = null;
        if (app.getFairScoreResult() != null) {
            ScoreComputation sim = scorer.score(ScoringInput.of(json.signals(app.getFairScoreResult()), emi, co));
            score = sim.score();
            band = sim.band();
            delta = sim.score() - app.getFairScoreResult().getScore();
        }
        return new WhatIfResponse(emi, totalPayment.subtract(request.amount()).max(BigDecimal.ZERO), totalPayment,
                income, eligibility.maxAllowedEmi(), eligibility.emiToIncomeRatio(), eligibility.eligible(), score, band, delta);
    }

    private LoanApplication loadForStatement(Long applicationId, UserPrincipal actor) {
        LoanApplication app = loanRepository.findWithDetailsById(applicationId)
                .orElseThrow(() -> new LoanNotFoundException(applicationId));
        guard.requireView(app, actor);
        guard.requireOwner(app, actor);
        guard.requireEditable(app);
        return app;
    }

    private void validateCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Please choose a CSV bank statement to upload");
        }
        long max = properties.storage().maxFileSizeBytes();
        if (file.getSize() > max) {
            throw new FileTooLargeException(max);
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".csv")) {
            throw new InvalidFileException("Bank statements must be CSV files (date,description,debit,credit,balance)");
        }
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(SNIFF_BYTES);
            for (byte b : head) {
                if (b == 0) {
                    throw new InvalidFileException("This file is not a text CSV (binary content detected)");
                }
            }
        } catch (IOException e) {
            throw new InvalidFileException("The uploaded file could not be read");
        }
    }
}
