package com.loanflow.scoring;

import org.springframework.stereotype.Component;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Writes the plain-language sentence shown to applicants for each factor. */
@Component
public class FactorNarrator {

    public String displayValue(FactorKey key, double raw, ScoringInput in) {
        return switch (key) {
            case INCOME_LEVEL -> rupees(raw) + " / month";
            case INCOME_STABILITY -> "Varies " + pct(raw) + " month to month";
            case INCOME_CONSISTENCY -> in.incomeMonths() + " of " + in.observedMonths() + " months";
            case BILL_REGULARITY -> in.billPaymentMonths() + " of " + in.observedMonths() + " months";
            case SAVINGS_RATIO -> pct(raw) + " of income saved";
            case EXISTING_EMI_BURDEN, RISKY_SPEND, NEW_EMI_AFFORDABILITY -> pct(raw) + " of income";
            case BOUNCES -> (int) raw + (raw == 1 ? " bounce" : " bounces");
        };
    }

    public String reason(FactorKey key, double raw, double normalized, ScoringInput in) {
        boolean positive = normalized > 0;
        int n = in.observedMonths();
        return switch (key) {
            case INCOME_LEVEL -> positive
                    ? "Your average income of " + rupees(raw) + " a month gives good room for repayments"
                    : "An average income of " + rupees(raw) + " a month leaves limited room for repayments";
            case INCOME_STABILITY -> positive
                    ? "Your monthly income stayed fairly steady (it varied by about " + pct(raw) + ")"
                    : "Your monthly income swung by about " + pct(raw) + " from month to month";
            case INCOME_CONSISTENCY -> in.incomeMonths() == n
                    ? "You received income in all " + n + " months"
                    + (in.incomeCoefficientOfVariation() > 0.2 ? ", even though the amount varied" : "")
                    : "Income arrived in only " + in.incomeMonths() + " of the last " + n
                    + " months, so repayments are harder to predict";
            case BILL_REGULARITY -> positive
                    ? "You paid rent or utility bills in " + in.billPaymentMonths() + " of " + n + " months without bounces"
                    : "Rent or utility bills were paid cleanly in only " + in.billPaymentMonths() + " of " + n + " months";
            case SAVINGS_RATIO -> raw >= 0.1
                    ? "You kept about " + pct(raw) + " of your income unspent, a buffer for difficult months"
                    : raw >= 0 ? "You spent almost all of your income, leaving a thin buffer"
                    : "You spent more than you earned over the period, leaving no buffer for an EMI";
            case EXISTING_EMI_BURDEN -> raw == 0
                    ? "You have no existing loan EMIs"
                    : (positive ? "Existing EMIs take a manageable " : "Existing EMIs already take ") + pct(raw)
                    + " of your income";
            case BOUNCES -> raw == 0
                    ? "No payment bounces in the last " + n + " months"
                    : (int) raw + " payment bounce" + (raw == 1 ? "" : "s") + " in the last " + n
                    + " months lowered your score";
            case RISKY_SPEND -> raw == 0
                    ? "No spending on betting or real-money gaming apps"
                    : "Betting or gaming spends were " + pct(raw) + " of your income";
            case NEW_EMI_AFFORDABILITY -> positive
                    ? "This EMI plus any existing EMIs would use " + pct(raw) + " of your income, which is comfortable"
                    : "This EMI plus existing EMIs would use " + pct(raw) + " of your income, which is stretched";
        };
    }

    /** Indian digit grouping (12,34,567) without depending on JVM locale data. */
    static String rupees(double amount) {
        long value = Math.round(amount);
        String digits = Long.toString(Math.abs(value));
        StringBuilder sb = new StringBuilder();
        int len = digits.length();
        if (len <= 3) {
            sb.append(digits);
        } else {
            String head = digits.substring(0, len - 3);
            String tail = digits.substring(len - 3);
            for (int i = 0; i < head.length(); i++) {
                if (i > 0 && (head.length() - i) % 2 == 0) {
                    sb.append(',');
                }
                sb.append(head.charAt(i));
            }
            sb.append(',').append(tail);
        }
        return (value < 0 ? "-₹" : "₹") + sb;
    }

    static String pct(double ratio) {
        double p = ratio * 100;
        DecimalFormat f = new DecimalFormat(Math.abs(p) < 10 ? "0.#" : "0", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return f.format(p) + "%";
    }
}
