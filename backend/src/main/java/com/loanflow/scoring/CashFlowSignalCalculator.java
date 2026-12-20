package com.loanflow.scoring;

import com.loanflow.entity.TransactionCategory;
import com.loanflow.entity.TransactionDirection;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Turns categorised transactions into the FairScore signals. Uses the most recent (up to) six
 * calendar months covered by the statement, counting months with no income as zero.
 */
@Component
public class CashFlowSignalCalculator {

    public static final int WINDOW_MONTHS = 6;

    public CashFlowSignals compute(List<CategorizedTransaction> transactions) {
        if (transactions.isEmpty()) {
            throw new IllegalArgumentException("No transactions to analyse");
        }
        YearMonth last = transactions.stream().map(t -> YearMonth.from(t.date())).max(Comparator.naturalOrder()).orElseThrow();
        YearMonth first = transactions.stream().map(t -> YearMonth.from(t.date())).min(Comparator.naturalOrder()).orElseThrow();
        YearMonth windowStart = last.minusMonths(WINDOW_MONTHS - 1L);
        if (first.isAfter(windowStart)) {
            windowStart = first;
        }

        Map<YearMonth, MonthBucket> buckets = new TreeMap<>();
        for (YearMonth m = windowStart; !m.isAfter(last); m = m.plusMonths(1)) {
            buckets.put(m, new MonthBucket());
        }
        for (CategorizedTransaction t : transactions) {
            MonthBucket b = buckets.get(YearMonth.from(t.date()));
            if (b != null) {
                b.add(t);
            }
        }

        int months = buckets.size();
        BigDecimal totalIncome = sum(buckets.values(), b -> b.income);
        BigDecimal totalSpend = sum(buckets.values(), b -> b.spend);
        BigDecimal totalEmi = sum(buckets.values(), b -> b.emi);
        BigDecimal totalBetting = sum(buckets.values(), b -> b.betting);

        double meanIncome = totalIncome.doubleValue() / months;
        double variance = buckets.values().stream()
                .mapToDouble(b -> Math.pow(b.income.doubleValue() - meanIncome, 2)).sum() / months;
        double cv = meanIncome > 0 ? Math.sqrt(variance) / meanIncome : 1.0;

        int incomeMonths = (int) buckets.values().stream().filter(b -> b.income.signum() > 0).count();
        int billMonths = (int) buckets.values().stream().filter(b -> b.billsPaid && b.bounces == 0).count();
        int bounces = buckets.values().stream().mapToInt(b -> b.bounces).sum();

        boolean hasIncome = totalIncome.signum() > 0;
        double savingsRatio = hasIncome ? totalIncome.subtract(totalSpend).doubleValue() / totalIncome.doubleValue() : -1.0;
        double emiBurden = hasIncome ? totalEmi.doubleValue() / totalIncome.doubleValue() : (totalEmi.signum() > 0 ? 1.0 : 0.0);
        double riskyRatio = hasIncome ? totalBetting.doubleValue() / totalIncome.doubleValue() : (totalBetting.signum() > 0 ? 1.0 : 0.0);

        List<CashFlowSignals.MonthlyCashFlow> monthly = buckets.entrySet().stream()
                .map(e -> new CashFlowSignals.MonthlyCashFlow(e.getKey().toString(), money(e.getValue().income),
                        money(e.getValue().spend), e.getValue().billsPaid && e.getValue().bounces == 0, e.getValue().bounces))
                .toList();

        return new CashFlowSignals(
                divide(totalIncome, months),
                divide(totalSpend, months),
                divide(totalEmi, months),
                round(cv, 4),
                incomeMonths,
                months,
                billMonths,
                round(savingsRatio, 4),
                round(emiBurden, 4),
                bounces,
                round(riskyRatio, 4),
                monthly);
    }

    private static BigDecimal sum(Collection<MonthBucket> buckets, Function<MonthBucket, BigDecimal> f) {
        return buckets.stream().map(f).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal divide(BigDecimal total, int months) {
        return total.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static double round(double v, int places) {
        return BigDecimal.valueOf(v).setScale(places, RoundingMode.HALF_UP).doubleValue();
    }

    private static final class MonthBucket {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal spend = BigDecimal.ZERO;
        BigDecimal emi = BigDecimal.ZERO;
        BigDecimal betting = BigDecimal.ZERO;
        boolean billsPaid;
        int bounces;

        void add(CategorizedTransaction t) {
            TransactionCategory c = t.category();
            if (t.direction() == TransactionDirection.CREDIT) {
                if (c.isIncome()) {
                    income = income.add(t.amount());
                }
                return;
            }
            if (c != TransactionCategory.SAVINGS_INVESTMENT) {
                spend = spend.add(t.amount()); // money moved into savings is not "spent"
            }
            switch (c) {
                case EMI -> emi = emi.add(t.amount());
                case BETTING -> betting = betting.add(t.amount());
                case RENT, UTILITY -> billsPaid = true;
                case BOUNCE_PENALTY -> bounces++;
                default -> {
                    // other spend only affects the savings ratio
                }
            }
        }
    }
}
