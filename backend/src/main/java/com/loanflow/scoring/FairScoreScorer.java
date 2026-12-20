package com.loanflow.scoring;

import com.loanflow.dto.FactorDto;
import com.loanflow.entity.ScoreBand;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Transparent, rule-based scorer.
 * <p>
 * Each factor's raw value is mapped onto [-1, +1] by a published piecewise-linear curve, then
 * weighted. The final score is {@code 600 + 300 * sum(w_i * s_i) / sum(w_i)}, so it always lies in
 * 300-900, 600 means "no evidence either way", and each factor's signed contribution in points is
 * exactly {@code 300 * w_i * s_i / sum(w_i)}. Contributions add up to the score; nothing is hidden.
 */
@Component
@RequiredArgsConstructor
public class FairScoreScorer {

    public static final int NEUTRAL_SCORE = 600;
    public static final int MIN_SCORE = 300;
    public static final int MAX_SCORE = 900;
    private static final double HALF_RANGE = 300.0;
    private static final double NEUTRAL_THRESHOLD = 0.5;

    static final Map<FactorKey, PiecewiseLinear> CURVES = new EnumMap<>(Map.of(
            FactorKey.INCOME_LEVEL, PiecewiseLinear.of(8000, -1, 15000, 0, 25000, 0.5, 50000, 1),
            FactorKey.INCOME_STABILITY, PiecewiseLinear.of(0.10, 1, 0.25, 0.5, 0.40, 0, 0.70, -1),
            FactorKey.INCOME_CONSISTENCY, PiecewiseLinear.of(0.50, -1, 0.67, -0.3, 0.83, 0.3, 1.0, 1),
            FactorKey.BILL_REGULARITY, PiecewiseLinear.of(0.33, -1, 0.67, 0, 1.0, 1),
            FactorKey.SAVINGS_RATIO, PiecewiseLinear.of(-0.10, -1, 0.0, -0.3, 0.10, 0.3, 0.25, 1),
            FactorKey.EXISTING_EMI_BURDEN, PiecewiseLinear.of(0.0, 0.5, 0.20, 0, 0.40, -0.6, 0.50, -1),
            FactorKey.BOUNCES, PiecewiseLinear.of(0, 1, 1, 0, 2, -0.5, 4, -1),
            FactorKey.RISKY_SPEND, PiecewiseLinear.of(0.0, 0.5, 0.02, 0, 0.05, -0.5, 0.10, -1),
            FactorKey.NEW_EMI_AFFORDABILITY, PiecewiseLinear.of(0.20, 1, 0.35, 0.3, 0.50, -0.5, 0.80, -1)));

    private final ScoringProperties properties;
    private final FactorNarrator narrator;

    public ScoreComputation score(ScoringInput in) {
        double totalWeight = properties.totalWeight();
        List<FactorDto> factors = new ArrayList<>();
        double sum = 0;
        for (FactorKey key : FactorKey.values()) {
            double raw = rawValue(key, in);
            double normalized = CURVES.get(key).apply(raw);
            double contribution = HALF_RANGE * properties.weight(key) * normalized / totalWeight;
            sum += contribution;
            String impact = contribution > NEUTRAL_THRESHOLD ? "POSITIVE"
                    : contribution < -NEUTRAL_THRESHOLD ? "NEGATIVE" : "NEUTRAL";
            factors.add(new FactorDto(key.name(), key.label(), round(raw, 4), narrator.displayValue(key, raw, in),
                    round(contribution, 1), impact, narrator.reason(key, raw, normalized, in)));
        }
        int score = (int) Math.round(Math.max(MIN_SCORE, Math.min(MAX_SCORE, NEUTRAL_SCORE + sum)));
        return new ScoreComputation(score, band(score), factors);
    }

    public ScoreBand band(int score) {
        ScoringProperties.Bands b = properties.bands();
        if (score >= b.excellent()) {
            return ScoreBand.EXCELLENT;
        }
        if (score >= b.good()) {
            return ScoreBand.GOOD;
        }
        if (score >= b.fair()) {
            return ScoreBand.FAIR;
        }
        return ScoreBand.RISKY;
    }

    static double rawValue(FactorKey key, ScoringInput in) {
        int months = Math.max(1, in.observedMonths());
        return switch (key) {
            case INCOME_LEVEL -> in.averageMonthlyIncome().doubleValue();
            case INCOME_STABILITY -> in.incomeCoefficientOfVariation();
            case INCOME_CONSISTENCY -> (double) in.incomeMonths() / months;
            case BILL_REGULARITY -> (double) in.billPaymentMonths() / months;
            case SAVINGS_RATIO -> in.savingsRatio();
            case EXISTING_EMI_BURDEN -> in.existingEmiBurden();
            case BOUNCES -> in.bounceCount();
            case RISKY_SPEND -> in.riskySpendRatio();
            case NEW_EMI_AFFORDABILITY -> {
                BigDecimal income = in.averageMonthlyIncome().add(in.coApplicantIncome());
                if (income.signum() <= 0) {
                    yield 1.0;
                }
                yield in.averageMonthlyExistingEmi().add(in.proposedEmi())
                        .divide(income, 6, RoundingMode.HALF_UP).doubleValue();
            }
        };
    }

    private static double round(double v, int places) {
        return BigDecimal.valueOf(v).setScale(places, RoundingMode.HALF_UP).doubleValue();
    }
}
