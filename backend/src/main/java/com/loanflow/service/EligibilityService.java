package com.loanflow.service;

import com.loanflow.config.LoanFlowProperties;
import com.loanflow.dto.EligibilityResponse;
import com.loanflow.entity.LoanApplication;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Affordability rule: the EMI may not exceed 50% of monthly income. Income is the verified
 * statement average when a FairScore exists (otherwise the declared income), plus any co-applicant.
 */
@Service
@RequiredArgsConstructor
public class EligibilityService {

    private final EmiCalculator emiCalculator;
    private final LoanFlowProperties properties;
    private final FairScoreJson fairScoreJson;

    public BigDecimal maxRatio() {
        return properties.eligibility().maxEmiToIncomeRatio();
    }

    public EligibilityResponse evaluate(BigDecimal amount, BigDecimal annualRate, int tenureMonths, BigDecimal monthlyIncome) {
        return evaluateEmi(emiCalculator.emi(amount, annualRate, tenureMonths), amount, tenureMonths, monthlyIncome);
    }

    public EligibilityResponse evaluateEmi(BigDecimal emi, BigDecimal amount, int tenureMonths, BigDecimal monthlyIncome) {
        BigDecimal income = monthlyIncome == null ? BigDecimal.ZERO : monthlyIncome;
        BigDecimal maxEmi = income.multiply(maxRatio()).setScale(2, RoundingMode.HALF_UP);
        boolean eligible = income.signum() > 0 && emi.compareTo(income.multiply(maxRatio())) <= 0;
        BigDecimal ratio = income.signum() > 0 ? emi.divide(income, 4, RoundingMode.HALF_UP) : BigDecimal.ONE;
        int risk = riskScore(ratio, amount, income, tenureMonths);
        String message = eligible
                ? "EMI is " + ratio.movePointRight(2).setScale(0, RoundingMode.HALF_UP) + "% of monthly income, within the 50% limit"
                : income.signum() <= 0 ? "Add your monthly income to check eligibility"
                : "EMI would be " + ratio.movePointRight(2).setScale(0, RoundingMode.HALF_UP) + "% of monthly income; the limit is 50%";
        return new EligibilityResponse(eligible, emi, income, maxEmi, ratio, risk, riskLevel(risk), message);
    }

    /**
     * Simple bureau-style risk score (0 = lowest risk, 100 = highest): 60 points from EMI-to-income,
     * 25 from loan size relative to five years of income, 15 from tenure length.
     */
    public int riskScore(BigDecimal emiToIncome, BigDecimal amount, BigDecimal monthlyIncome, int tenureMonths) {
        double ratioPart = Math.min(1.0, emiToIncome.doubleValue() / 0.6) * 60;
        double fiveYearIncome = monthlyIncome.doubleValue() * 60;
        double amountPart = fiveYearIncome > 0 ? Math.min(1.0, amount.doubleValue() / fiveYearIncome) * 25 : 25;
        double tenurePart = Math.min(1.0, tenureMonths / 360.0) * 15;
        return (int) Math.round(ratioPart + amountPart + tenurePart);
    }

    public String riskLevel(int risk) {
        return risk <= 30 ? "LOW" : risk <= 60 ? "MEDIUM" : "HIGH";
    }

    /** Applicant income used for decisions, excluding any co-applicant. */
    public BigDecimal applicantIncome(LoanApplication app) {
        if (app.getFairScoreResult() != null) {
            return fairScoreJson.signals(app.getFairScoreResult()).averageMonthlyIncome();
        }
        BigDecimal declared = app.getApplicant().getMonthlyIncome();
        return declared == null ? BigDecimal.ZERO : declared;
    }

    /** Applicant plus co-applicant income. */
    public BigDecimal effectiveIncome(LoanApplication app) {
        BigDecimal co = app.getCoApplicantIncome() == null ? BigDecimal.ZERO : app.getCoApplicantIncome();
        return applicantIncome(app).add(co);
    }

    public EligibilityResponse evaluate(LoanApplication app) {
        return evaluateEmi(app.getEmi(), app.getAmount(), app.getTenureMonths(), effectiveIncome(app));
    }
}
