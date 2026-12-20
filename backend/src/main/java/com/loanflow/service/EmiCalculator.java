package com.loanflow.service;

import com.loanflow.dto.EmiResponse;
import com.loanflow.dto.EmiScheduleRow;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Standard reducing-balance EMI: {@code EMI = P * r * (1+r)^n / ((1+r)^n - 1)} with r the monthly rate.
 * All arithmetic is BigDecimal; money is rounded HALF_UP to paise. The last instalment absorbs
 * rounding drift so the schedule always ends at exactly zero.
 */
@Component
public class EmiCalculator {

    private static final MathContext MC = new MathContext(20, RoundingMode.HALF_UP);
    private static final BigDecimal MONTHS_PER_YEAR_PERCENT = BigDecimal.valueOf(1200);

    public BigDecimal emi(BigDecimal principal, BigDecimal annualRatePercent, int tenureMonths) {
        validate(principal, annualRatePercent, tenureMonths);
        if (principal.signum() == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (annualRatePercent.signum() == 0) {
            return principal.divide(BigDecimal.valueOf(tenureMonths), 2, RoundingMode.HALF_UP);
        }
        BigDecimal r = monthlyRate(annualRatePercent);
        BigDecimal factor = BigDecimal.ONE.add(r).pow(tenureMonths, MC);
        return principal.multiply(r, MC).multiply(factor, MC)
                .divide(factor.subtract(BigDecimal.ONE), MC)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public EmiResponse schedule(BigDecimal principal, BigDecimal annualRatePercent, int tenureMonths) {
        BigDecimal emi = emi(principal, annualRatePercent, tenureMonths);
        BigDecimal r = annualRatePercent.signum() == 0 ? BigDecimal.ZERO : monthlyRate(annualRatePercent);
        BigDecimal balance = principal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalInterest = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        List<EmiScheduleRow> rows = new ArrayList<>(tenureMonths);

        for (int month = 1; month <= tenureMonths; month++) {
            BigDecimal interest = balance.multiply(r).setScale(2, RoundingMode.HALF_UP);
            BigDecimal principalPart = emi.subtract(interest);
            BigDecimal payment = emi;
            if (month == tenureMonths || principalPart.compareTo(balance) > 0) {
                principalPart = balance;
                payment = principalPart.add(interest);
            }
            balance = balance.subtract(principalPart);
            totalInterest = totalInterest.add(interest);
            totalPaid = totalPaid.add(payment);
            rows.add(new EmiScheduleRow(month, payment, principalPart, interest, balance));
        }
        return new EmiResponse(principal.setScale(2, RoundingMode.HALF_UP), annualRatePercent, tenureMonths, emi,
                totalInterest, totalPaid, rows);
    }

    public BigDecimal totalInterest(BigDecimal principal, BigDecimal annualRatePercent, int tenureMonths) {
        return emi(principal, annualRatePercent, tenureMonths).multiply(BigDecimal.valueOf(tenureMonths))
                .subtract(principal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal monthlyRate(BigDecimal annualRatePercent) {
        return annualRatePercent.divide(MONTHS_PER_YEAR_PERCENT, MC);
    }

    private static void validate(BigDecimal principal, BigDecimal rate, int tenure) {
        if (principal == null || principal.signum() < 0) {
            throw new IllegalArgumentException("Principal must be zero or positive");
        }
        if (rate == null || rate.signum() < 0) {
            throw new IllegalArgumentException("Interest rate must be zero or positive");
        }
        if (tenure <= 0) {
            throw new IllegalArgumentException("Tenure must be at least 1 month");
        }
    }
}
