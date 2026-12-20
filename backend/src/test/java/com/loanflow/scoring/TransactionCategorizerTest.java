package com.loanflow.scoring;

import com.loanflow.TestFixtures;
import com.loanflow.entity.TransactionCategory;
import com.loanflow.entity.TransactionDirection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionCategorizerTest {

    private final TransactionCategorizer categorizer = new TransactionCategorizer(TestFixtures.scoringProperties(), List.of());

    private static ParsedTransaction txn(String description, TransactionDirection direction) {
        return new ParsedTransaction(LocalDate.of(2026, 6, 1), description, BigDecimal.TEN, direction, null);
    }

    @ParameterizedTest(name = "{0} ({1}) → {2}")
    @CsvSource({
            "SALARY CREDIT ACME TECHNOLOGIES, CREDIT, SALARY",
            "NEFT SAL CR INFOSYS, CREDIT, SALARY",
            "SWIGGY PAYOUT DELIVERY PARTNER, CREDIT, GIG_INCOME",
            "ZOMATO WEEKLY SETTLEMENT, CREDIT, GIG_INCOME",
            "UBER DRIVER EARNINGS, CREDIT, GIG_INCOME",
            "RAPIDO CAPTAIN PAYOUT, CREDIT, GIG_INCOME",
            "URBAN COMPANY PARTNER PAYOUT, CREDIT, GIG_INCOME",
            "UPI/CR CUSTOMER TIP, CREDIT, UPI_INCOME",
            "NEFT CR FROM CLIENT PAYMENT, CREDIT, UPI_INCOME",
            "BESCOM ELECTRICITY BILL, DEBIT, UTILITY",
            "TNEB ELECTRICITY BILL, DEBIT, UTILITY",
            "AIRTEL POSTPAID BILL, DEBIT, UTILITY",
            "JIO PREPAID RECHARGE, DEBIT, UTILITY",
            "RENT TRANSFER TO LANDLORD, DEBIT, RENT",
            "BAJAJ FINANCE EMI BIKE LOAN, DEBIT, EMI",
            "SIP HDFC MUTUAL FUND, DEBIT, SAVINGS_INVESTMENT",
            "DREAM11 GAME DEPOSIT, DEBIT, BETTING",
            "ONLINE CASINO TOPUP, DEBIT, BETTING",
            "BET365 DEPOSIT BET, DEBIT, BETTING",
            "ECS BOUNCE CHARGES, DEBIT, BOUNCE_PENALTY",
            "NACH RTN CHG BAJAJ FINANCE, DEBIT, BOUNCE_PENALTY",
            "INSUFFICIENT FUNDS CHARGES, DEBIT, BOUNCE_PENALTY",
            "CHQ RETURN CHG, DEBIT, BOUNCE_PENALTY",
            "AMAZON PAY SHOPPING, DEBIT, OTHER"
    })
    void mapsKeywordsToCategories(String description, TransactionDirection direction, TransactionCategory expected) {
        assertThat(categorizer.categorize(txn(description, direction))).isEqualTo(expected);
    }

    @Test
    void gigPlatformDebitsAreSpendingNotIncome() {
        assertThat(categorizer.categorize(txn("UPI/DR SWIGGY ORDER", TransactionDirection.DEBIT))).isEqualTo(TransactionCategory.OTHER);
        assertThat(categorizer.categorize(txn("ZOMATO ORDER", TransactionDirection.DEBIT))).isEqualTo(TransactionCategory.OTHER);
    }

    @Test
    void matchesWholeWordsOnly() {
        // "BET" must not match inside "BETTER", "OLA" not inside "COLA", "SIP" not inside "GOSSIP"
        assertThat(categorizer.categorize(txn("BETTER HOMES STORE", TransactionDirection.DEBIT))).isEqualTo(TransactionCategory.OTHER);
        assertThat(categorizer.categorize(txn("COCA COLA REFUND", TransactionDirection.CREDIT))).isEqualTo(TransactionCategory.OTHER);
        assertThat(categorizer.categorize(txn("GOSSIP CAFE", TransactionDirection.DEBIT))).isEqualTo(TransactionCategory.OTHER);
    }

    @Test
    void bounceChargeMentioningEmiCountsAsBounce() {
        assertThat(categorizer.categorize(txn("EMI BOUNCE CHARGES", TransactionDirection.DEBIT))).isEqualTo(TransactionCategory.BOUNCE_PENALTY);
    }

    @Test
    void customRuleBeansAreAppliedInOrder() {
        CategoryRule refunds = new CategoryRule() {
            @Override
            public Optional<TransactionCategory> match(ParsedTransaction t) {
                return t.description().contains("SALARY ADVANCE") ? Optional.of(TransactionCategory.OTHER) : Optional.empty();
            }

            @Override
            public int order() {
                return 0; // before every keyword rule
            }
        };
        TransactionCategorizer custom = new TransactionCategorizer(TestFixtures.scoringProperties(), List.of(refunds));
        assertThat(custom.categorize(txn("SALARY ADVANCE RECOVERY", TransactionDirection.CREDIT))).isEqualTo(TransactionCategory.OTHER);
        assertThat(custom.categorize(txn("SALARY CREDIT", TransactionDirection.CREDIT))).isEqualTo(TransactionCategory.SALARY);
    }
}
