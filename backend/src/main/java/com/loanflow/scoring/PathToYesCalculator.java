package com.loanflow.scoring;

import com.loanflow.service.EmiCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Finds the nearest eligible alternatives to a request the applicant cannot currently get.
 * Amount and tenure use binary search over the (monotonic) EMI function, so every suggestion is
 * eligible and the next step beyond it is not.
 */
@Component
@RequiredArgsConstructor
public class PathToYesCalculator {

    public static final BigDecimal AMOUNT_STEP = BigDecimal.valueOf(1000);
    public static final BigDecimal INCOME_STEP = BigDecimal.valueOf(100);

    private final EmiCalculator emiCalculator;

    public boolean isEligible(BigDecimal emi, BigDecimal monthlyIncome, BigDecimal maxRatio) {
        return emi.compareTo(monthlyIncome.multiply(maxRatio)) <= 0;
    }

    /** Largest multiple of 1,000 in [minAmount, maxAmount] whose EMI fits; empty if even minAmount does not. */
    public Optional<BigDecimal> maxEligibleAmount(BigDecimal monthlyIncome, BigDecimal maxRatio, BigDecimal annualRate,
                                                  int tenureMonths, BigDecimal minAmount, BigDecimal maxAmount) {
        long lo = minAmount.divide(AMOUNT_STEP, 0, RoundingMode.CEILING).longValue();
        long hi = maxAmount.divide(AMOUNT_STEP, 0, RoundingMode.FLOOR).longValue();
        if (lo > hi || !fits(steps(lo), tenureMonths, annualRate, monthlyIncome, maxRatio)) {
            return Optional.empty();
        }
        while (lo < hi) {
            long mid = lo + (hi - lo + 1) / 2;
            if (fits(steps(mid), tenureMonths, annualRate, monthlyIncome, maxRatio)) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return Optional.of(steps(lo));
    }

    /** Smallest tenure in [minTenure, maxTenure] that makes the amount eligible; empty if none does. */
    public Optional<Integer> minEligibleTenure(BigDecimal amount, BigDecimal monthlyIncome, BigDecimal maxRatio,
                                               BigDecimal annualRate, int minTenure, int maxTenure) {
        if (minTenure > maxTenure || !fits(amount, maxTenure, annualRate, monthlyIncome, maxRatio)) {
            return Optional.empty();
        }
        int lo = minTenure;
        int hi = maxTenure;
        while (lo < hi) {
            int mid = lo + (hi - lo) / 2;
            if (fits(amount, mid, annualRate, monthlyIncome, maxRatio)) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return Optional.of(lo);
    }

    /** Extra monthly income (rounded up to the next ₹100) a co-applicant must bring for the EMI to fit. */
    public BigDecimal coApplicantIncomeNeeded(BigDecimal emi, BigDecimal monthlyIncome, BigDecimal maxRatio) {
        BigDecimal requiredIncome = emi.divide(maxRatio, 2, RoundingMode.CEILING);
        BigDecimal gap = requiredIncome.subtract(monthlyIncome);
        if (gap.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return gap.divide(INCOME_STEP, 0, RoundingMode.CEILING).multiply(INCOME_STEP);
    }

    private static BigDecimal steps(long n) {
        return BigDecimal.valueOf(n).multiply(AMOUNT_STEP);
    }

    private boolean fits(BigDecimal amount, int tenure, BigDecimal rate, BigDecimal income, BigDecimal maxRatio) {
        return isEligible(emiCalculator.emi(amount, rate, tenure), income, maxRatio);
    }
}
