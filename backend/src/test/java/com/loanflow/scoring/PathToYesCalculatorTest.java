package com.loanflow.scoring;

import com.loanflow.service.EmiCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PathToYesCalculatorTest {

    private static final BigDecimal RATIO = new BigDecimal("0.50");
    private final EmiCalculator emi = new EmiCalculator();
    private final PathToYesCalculator calc = new PathToYesCalculator(emi);

    private boolean eligible(BigDecimal amount, BigDecimal rate, int tenure, BigDecimal income) {
        return calc.isEligible(emi.emi(amount, rate, tenure), income, RATIO);
    }

    @ParameterizedTest(name = "income ₹{0}, {1}% for {2} months")
    @CsvSource({"15000, 12.5, 36", "22000, 9.25, 60", "40000, 8.5, 240", "9000, 10, 12"})
    void suggestedAmountIsEligibleAndOneStepMoreIsNot(long income, String rate, int tenure) {
        BigDecimal r = new BigDecimal(rate);
        BigDecimal inc = BigDecimal.valueOf(income);
        Optional<BigDecimal> amount = calc.maxEligibleAmount(inc, RATIO, r, tenure, BigDecimal.valueOf(50000), BigDecimal.valueOf(50_000_000));
        assertThat(amount).isPresent();
        assertThat(eligible(amount.get(), r, tenure, inc)).isTrue();
        assertThat(eligible(amount.get().add(PathToYesCalculator.AMOUNT_STEP), r, tenure, inc)).isFalse();
    }

    @Test
    void karthikCanBorrowAboutTwoPointTwoLakhOverThreeYears() {
        // income 15,000 → max EMI 7,500; at 12.5% for 36 months that is ≈ ₹2.24 lakh
        BigDecimal amount = calc.maxEligibleAmount(BigDecimal.valueOf(15000), RATIO, new BigDecimal("12.5"), 36,
                BigDecimal.valueOf(50000), BigDecimal.valueOf(300000)).orElseThrow();
        assertThat(amount).isBetween(BigDecimal.valueOf(220000), BigDecimal.valueOf(230000));
    }

    @Test
    void suggestedTenureIsEligibleAndOneMonthShorterIsNot() {
        BigDecimal amount = BigDecimal.valueOf(300000);
        BigDecimal rate = new BigDecimal("12.5");
        BigDecimal income = BigDecimal.valueOf(15000);
        int tenure = calc.minEligibleTenure(amount, income, RATIO, rate, 12, 60).orElseThrow();
        assertThat(eligible(amount, rate, tenure, income)).isTrue();
        assertThat(eligible(amount, rate, tenure - 1, income)).isFalse();
    }

    @Test
    void noTenureWorksWhenEvenTheLongestIsTooExpensive() {
        assertThat(calc.minEligibleTenure(BigDecimal.valueOf(2_000_000), BigDecimal.valueOf(15000), RATIO,
                new BigDecimal("12.5"), 12, 60)).isEmpty();
    }

    @Test
    void noAmountWorksWhenEvenTheMinimumIsTooExpensive() {
        assertThat(calc.maxEligibleAmount(BigDecimal.valueOf(1000), RATIO, new BigDecimal("12.5"), 12,
                BigDecimal.valueOf(50000), BigDecimal.valueOf(300000))).isEmpty();
    }

    @Test
    void coApplicantIncomeIsJustEnoughAndHundredLessIsNot() {
        BigDecimal loanEmi = emi.emi(BigDecimal.valueOf(300000), new BigDecimal("12.5"), 36); // ≈ 10,036
        BigDecimal income = BigDecimal.valueOf(15000);
        BigDecimal needed = calc.coApplicantIncomeNeeded(loanEmi, income, RATIO);
        assertThat(needed.remainder(PathToYesCalculator.INCOME_STEP)).isEqualByComparingTo("0");
        assertThat(calc.isEligible(loanEmi, income.add(needed), RATIO)).isTrue();
        assertThat(calc.isEligible(loanEmi, income.add(needed).subtract(PathToYesCalculator.INCOME_STEP), RATIO)).isFalse();
    }

    @Test
    void noCoApplicantNeededWhenAlreadyEligible() {
        assertThat(calc.coApplicantIncomeNeeded(BigDecimal.valueOf(5000), BigDecimal.valueOf(20000), RATIO)).isEqualByComparingTo("0");
    }
}
