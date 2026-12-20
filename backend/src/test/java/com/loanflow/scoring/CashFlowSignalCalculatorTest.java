package com.loanflow.scoring;

import com.loanflow.entity.TransactionCategory;
import com.loanflow.entity.TransactionDirection;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.loanflow.entity.TransactionCategory.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Every expected value below is computed by hand in the comments. */
class CashFlowSignalCalculatorTest {

    private final CashFlowSignalCalculator calculator = new CashFlowSignalCalculator();

    private static CategorizedTransaction in(String date, long amount, TransactionCategory c) {
        return new CategorizedTransaction(LocalDate.parse(date), c.name(), BigDecimal.valueOf(amount), TransactionDirection.CREDIT, null, c);
    }

    private static CategorizedTransaction out(String date, long amount, TransactionCategory c) {
        return new CategorizedTransaction(LocalDate.parse(date), c.name(), BigDecimal.valueOf(amount), TransactionDirection.DEBIT, null, c);
    }

    /**
     * Three months. Income: Jan 10,000 / Feb 20,000 / Mar 0 → total 30,000, mean 10,000.
     * Population std dev = sqrt((0² + 10,000² + 10,000²) / 3) = 8,164.97 → CV 0.8165.
     * Spend (excl. savings): Jan 4,000 rent + 1,000 EMI; Feb 500 electricity + 300 betting + 200 bounce;
     * Mar 2,000 other → 8,000. Savings ratio = (30,000 − 8,000) / 30,000 = 0.7333.
     * EMI burden = 1,000 / 30,000 = 0.0333. Risky = 300 / 30,000 = 0.01. Bounces = 1.
     * Bill months: Jan (rent, no bounce) yes; Feb (utility but bounced) no; Mar no → 1.
     */
    @Test
    void computesSignalsByHand() {
        List<CategorizedTransaction> t = List.of(
                in("2026-01-01", 10000, SALARY),
                out("2026-01-03", 4000, RENT),
                out("2026-01-05", 1000, EMI),
                out("2026-01-10", 5000, SAVINGS_INVESTMENT),
                in("2026-02-02", 15000, GIG_INCOME),
                in("2026-02-20", 5000, UPI_INCOME),
                in("2026-02-21", 9999, OTHER), // a non-income credit (e.g. refund) is ignored
                out("2026-02-07", 500, UTILITY),
                out("2026-02-08", 300, BETTING),
                out("2026-02-09", 200, BOUNCE_PENALTY),
                out("2026-03-15", 2000, OTHER));

        CashFlowSignals s = calculator.compute(t);

        assertThat(s.observedMonths()).isEqualTo(3);
        assertThat(s.averageMonthlyIncome()).isEqualByComparingTo("10000.00");
        assertThat(s.incomeMonths()).isEqualTo(2);
        assertThat(s.incomeCoefficientOfVariation()).isCloseTo(0.8165, within(0.0001));
        assertThat(s.savingsRatio()).isCloseTo(0.7333, within(0.0001));
        assertThat(s.existingEmiBurden()).isCloseTo(0.0333, within(0.0001));
        assertThat(s.riskySpendRatio()).isCloseTo(0.01, within(0.0001));
        assertThat(s.bounceCount()).isEqualTo(1);
        assertThat(s.billPaymentMonths()).isEqualTo(1);
        assertThat(s.averageMonthlySpend()).isEqualByComparingTo("2666.67");
        assertThat(s.months()).extracting(CashFlowSignals.MonthlyCashFlow::month).containsExactly("2026-01", "2026-02", "2026-03");
    }

    @Test
    void steadySalaryHasZeroVariation() {
        List<CategorizedTransaction> t = new ArrayList<>();
        for (int m = 1; m <= 6; m++) {
            t.add(in(String.format("2026-%02d-01", m), 50000, SALARY));
            t.add(out(String.format("2026-%02d-05", m), 10000, RENT));
        }
        CashFlowSignals s = calculator.compute(t);
        assertThat(s.incomeCoefficientOfVariation()).isZero();
        assertThat(s.incomeMonths()).isEqualTo(6);
        assertThat(s.billPaymentMonths()).isEqualTo(6);
        assertThat(s.savingsRatio()).isCloseTo(0.8, within(1e-9));
    }

    @Test
    void usesOnlyTheMostRecentSixMonths() {
        List<CategorizedTransaction> t = new ArrayList<>();
        t.add(in("2025-12-01", 999999, SALARY)); // 7 months before the last month: outside the window
        for (int m = 1; m <= 6; m++) {
            t.add(in(String.format("2026-%02d-01", m), 30000, SALARY));
        }
        CashFlowSignals s = calculator.compute(t);
        assertThat(s.observedMonths()).isEqualTo(6);
        assertThat(s.averageMonthlyIncome()).isEqualByComparingTo("30000.00");
    }

    @Test
    void noIncomeAtAllIsTheWorstCase() {
        CashFlowSignals s = calculator.compute(List.of(out("2026-01-01", 1000, OTHER), out("2026-02-01", 1000, BETTING)));
        assertThat(s.averageMonthlyIncome()).isEqualByComparingTo("0");
        assertThat(s.incomeCoefficientOfVariation()).isEqualTo(1.0);
        assertThat(s.savingsRatio()).isEqualTo(-1.0);
        assertThat(s.riskySpendRatio()).isEqualTo(1.0);
    }
}
