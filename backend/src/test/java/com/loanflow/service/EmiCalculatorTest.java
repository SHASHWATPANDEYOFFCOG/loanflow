package com.loanflow.service;

import com.loanflow.dto.EmiResponse;
import com.loanflow.dto.EmiScheduleRow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmiCalculatorTest {

    private final EmiCalculator calculator = new EmiCalculator();

    @ParameterizedTest(name = "₹{0} at {1}% for {2} months → ₹{3}")
    @CsvSource({
            "100000, 10, 12, 8791.59",
            "500000, 8.5, 240, 4339.12",
            "1000000, 7.5, 240, 8055.93",
            "300000, 12.5, 36, 10036.09",
            "250000, 9.25, 60, 5219.97"
    })
    void matchesKnownEmiValues(String principal, String rate, int tenure, String expected) {
        assertThat(calculator.emi(new BigDecimal(principal), new BigDecimal(rate), tenure))
                .isEqualByComparingTo(expected);
    }

    @Test
    void zeroInterestSplitsPrincipalEvenly() {
        assertThat(calculator.emi(BigDecimal.valueOf(120000), BigDecimal.ZERO, 12)).isEqualByComparingTo("10000.00");
        EmiResponse schedule = calculator.schedule(BigDecimal.valueOf(100000), BigDecimal.ZERO, 3);
        assertThat(schedule.totalInterest()).isEqualByComparingTo("0");
        assertThat(schedule.schedule()).extracting(EmiScheduleRow::interest).allMatch(i -> i.signum() == 0);
        assertThat(schedule.schedule().get(2).balance()).isEqualByComparingTo("0");
    }

    @Test
    void singleMonthTenureRepaysPrincipalPlusOneMonthInterest() {
        assertThat(calculator.emi(BigDecimal.valueOf(12000), BigDecimal.valueOf(12), 1)).isEqualByComparingTo("12120.00");
    }

    @Test
    void scheduleEndsAtZeroAndPrincipalPartsSumToLoan() {
        EmiResponse r = calculator.schedule(BigDecimal.valueOf(750000), new BigDecimal("9.25"), 84);
        assertThat(r.schedule()).hasSize(84);
        assertThat(r.schedule().get(83).balance()).isEqualByComparingTo("0");
        BigDecimal principalSum = r.schedule().stream().map(EmiScheduleRow::principal).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(principalSum).isEqualByComparingTo("750000");
        assertThat(r.totalPayment()).isEqualByComparingTo(r.principal().add(r.totalInterest()));
        // interest falls and principal rises every month on a reducing balance
        assertThat(r.schedule().get(0).interest()).isGreaterThan(r.schedule().get(40).interest());
        assertThat(r.schedule().get(0).principal()).isLessThan(r.schedule().get(40).principal());
    }

    @Test
    void longerTenureLowersEmiButRaisesTotalInterest() {
        BigDecimal p = BigDecimal.valueOf(500000);
        BigDecimal rate = BigDecimal.TEN;
        assertThat(calculator.emi(p, rate, 60)).isLessThan(calculator.emi(p, rate, 36));
        assertThat(calculator.totalInterest(p, rate, 60)).isGreaterThan(calculator.totalInterest(p, rate, 36));
    }

    @Test
    void rejectsInvalidInputs() {
        assertThatThrownBy(() -> calculator.emi(BigDecimal.valueOf(-1), BigDecimal.TEN, 12)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.emi(BigDecimal.TEN, BigDecimal.valueOf(-2), 12)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.emi(BigDecimal.TEN, BigDecimal.TEN, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
