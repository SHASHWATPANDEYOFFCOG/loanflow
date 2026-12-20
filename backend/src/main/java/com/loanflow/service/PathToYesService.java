package com.loanflow.service;

import com.loanflow.dto.PathToYesDto;
import com.loanflow.dto.PathToYesOption;
import com.loanflow.entity.LoanApplication;
import com.loanflow.entity.LoanProduct;
import com.loanflow.entity.ScoreBand;
import com.loanflow.exception.LoanNotFoundException;
import com.loanflow.repository.LoanApplicationRepository;
import com.loanflow.scoring.CashFlowSignals;
import com.loanflow.scoring.FairScoreScorer;
import com.loanflow.scoring.PathToYesCalculator;
import com.loanflow.scoring.ScoreComputation;
import com.loanflow.scoring.ScoringInput;
import com.loanflow.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** "What would make me eligible?" Builds the three option cards shown to a declined applicant. */
@Service
@RequiredArgsConstructor
public class PathToYesService {

    private final LoanApplicationRepository loanRepository;
    private final LoanAccessGuard guard;
    private final EligibilityService eligibilityService;
    private final PathToYesCalculator calculator;
    private final EmiCalculator emiCalculator;
    private final FairScoreScorer scorer;
    private final FairScoreJson json;

    @Transactional(readOnly = true)
    public PathToYesDto compute(Long applicationId, UserPrincipal actor) {
        LoanApplication app = loanRepository.findWithDetailsById(applicationId)
                .orElseThrow(() -> new LoanNotFoundException(applicationId));
        guard.requireView(app, actor);

        LoanProduct product = app.getLoanProduct();
        BigDecimal rate = app.getInterestRate();
        BigDecimal ratio = eligibilityService.maxRatio();
        BigDecimal existingCo = app.getCoApplicantIncome() == null ? BigDecimal.ZERO : app.getCoApplicantIncome();
        BigDecimal income = eligibilityService.effectiveIncome(app);
        boolean eligible = calculator.isEligible(app.getEmi(), income, ratio);
        CashFlowSignals signals = app.getFairScoreResult() == null ? null : json.signals(app.getFairScoreResult());

        List<PathToYesOption> options = new ArrayList<>();
        if (!eligible) {
            BigDecimal cap = product.getMaxAmount().min(app.getAmount());
            options.add(calculator.maxEligibleAmount(income, ratio, rate, app.getTenureMonths(), product.getMinAmount(), cap)
                    .map(amount -> option("MAX_AMOUNT", "Borrow a little less",
                            "Keep the same tenure and borrow up to this amount.", amount, app.getTenureMonths(),
                            existingCo, income, rate, ratio, signals))
                    .orElse(unavailable("MAX_AMOUNT", "Borrow a little less",
                            "Even the product's minimum amount does not fit your income at this tenure.")));

            options.add(calculator.minEligibleTenure(app.getAmount(), income, ratio, rate, product.getMinTenureMonths(),
                            product.getMaxTenureMonths())
                    .map(tenure -> option("MIN_TENURE", "Take a longer tenure",
                            "Keep the full amount and repay over more months.", app.getAmount(), tenure, existingCo,
                            income, rate, ratio, signals))
                    .orElse(unavailable("MIN_TENURE", "Take a longer tenure",
                            "The full amount does not fit even at the product's longest tenure of "
                                    + product.getMaxTenureMonths() + " months.")));

            BigDecimal needed = calculator.coApplicantIncomeNeeded(app.getEmi(), income, ratio);
            BigDecimal totalCo = existingCo.add(needed);
            options.add(option("CO_APPLICANT", "Add a co-applicant",
                    "A family member with at least this monthly income can apply with you.", app.getAmount(),
                    app.getTenureMonths(), totalCo, income.add(needed), rate, ratio, signals));
        }
        return new PathToYesDto(eligible, app.getAmount(), app.getTenureMonths(), app.getEmi(), income,
                income.multiply(ratio).setScale(2, RoundingMode.HALF_UP), rate, options);
    }

    private PathToYesOption option(String type, String title, String description, BigDecimal amount, int tenure,
                                   BigDecimal coIncome, BigDecimal totalIncome, BigDecimal rate, BigDecimal ratio,
                                   CashFlowSignals signals) {
        BigDecimal emi = emiCalculator.emi(amount, rate, tenure);
        BigDecimal emiRatio = totalIncome.signum() > 0 ? emi.divide(totalIncome, 4, RoundingMode.HALF_UP) : BigDecimal.ONE;
        Integer score = null;
        ScoreBand band = null;
        if (signals != null) {
            ScoreComputation sim = scorer.score(ScoringInput.of(signals, emi, coIncome));
            score = sim.score();
            band = sim.band();
        }
        return new PathToYesOption(type, title, description, true, amount, tenure, coIncome, emi, emiRatio,
                calculator.isEligible(emi, totalIncome, ratio), score, band);
    }

    private static PathToYesOption unavailable(String type, String title, String description) {
        return new PathToYesOption(type, title, description, false, null, 0, null, null, null, false, null, null);
    }
}
