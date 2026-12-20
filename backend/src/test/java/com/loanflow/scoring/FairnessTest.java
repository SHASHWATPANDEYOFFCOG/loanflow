package com.loanflow.scoring;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fairness by construction: the scorer's input types cannot carry protected or proxy attributes.
 * If someone adds such a field, this test fails the build.
 */
class FairnessTest {

    private static final List<String> FORBIDDEN = List.of(
            "gender", "sex", "religion", "caste", "community", "marital", "spouse", "pincode", "pin", "zip", "postal",
            "address", "city", "state", "age", "birth", "dob", "nationality", "ethnicity", "name");

    @Test
    void scoringInputHasNoProtectedAttributes() {
        assertNoForbiddenComponents(ScoringInput.class);
    }

    @Test
    void cashFlowSignalsHaveNoProtectedAttributes() {
        assertNoForbiddenComponents(CashFlowSignals.class);
        assertNoForbiddenComponents(CashFlowSignals.MonthlyCashFlow.class);
    }

    @Test
    void excludedAttributesArePublishedToApplicants() {
        assertThat(FairnessPolicy.EXCLUDED_ATTRIBUTES)
                .containsExactlyInAnyOrder("gender", "religion", "caste", "marital status", "pincode");
    }

    @Test
    void scorerOnlyAcceptsTheScoringInput() {
        assertThat(Arrays.stream(FairScoreScorer.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("score"))
                .flatMap(m -> Arrays.stream(m.getParameterTypes())))
                .containsOnly(ScoringInput.class);
    }

    private static void assertNoForbiddenComponents(Class<?> type) {
        for (RecordComponent c : type.getRecordComponents()) {
            assertThat(tokens(c.getName()))
                    .as("%s.%s looks like a protected or proxy attribute", type.getSimpleName(), c.getName())
                    .doesNotContainAnyElementsOf(FORBIDDEN);
        }
    }

    @Test
    void tokenizerSplitsCamelCase() {
        assertThat(tokens("averageMonthlyIncome")).containsExactly("average", "monthly", "income");
        assertThat(tokens("applicantPincode")).contains("pincode");
    }

    /** Splits camelCase names into lower-case words: averageMonthlyIncome → [average, monthly, income]. */
    private static List<String> tokens(String name) {
        return Arrays.stream(name.split("(?<=[a-z0-9])(?=[A-Z])|_"))
                .map(s -> s.toLowerCase(Locale.ROOT))
                .toList();
    }
}
