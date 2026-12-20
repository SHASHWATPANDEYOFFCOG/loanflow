package com.loanflow.scoring;

import com.loanflow.dto.FactorDto;
import com.loanflow.entity.ScoreBand;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FairScoreExplainerTest {

    private final FairScoreExplainer explainer = new FairScoreExplainer();

    private static FactorDto f(String key, double contribution) {
        String impact = contribution > 0.5 ? "POSITIVE" : contribution < -0.5 ? "NEGATIVE" : "NEUTRAL";
        return new FactorDto(key, key, 0, "", contribution, impact, key + " reason");
    }

    private final List<FactorDto> factors = List.of(
            f("A", 12.0), f("B", 40.5), f("C", -3.0), f("D", 0.2), f("E", 25.0),
            f("F", -52.1), f("G", 5.0), f("H", -20.0), f("I", -0.4), f("J", -9.9));

    @Test
    void topPositiveAreTheThreeLargestPositiveContributionsInOrder() {
        assertThat(explainer.topPositive(factors)).extracting(FactorDto::key).containsExactly("B", "E", "A");
    }

    @Test
    void topNegativeAreTheThreeMostNegativeContributionsInOrder() {
        assertThat(explainer.topNegative(factors)).extracting(FactorDto::key).containsExactly("F", "H", "J");
    }

    @Test
    void neutralFactorsAreNeverListedAsReasons() {
        assertThat(explainer.topPositive(factors)).extracting(FactorDto::key).doesNotContain("D");
        assertThat(explainer.topNegative(factors)).extracting(FactorDto::key).doesNotContain("I");
    }

    @Test
    void returnsFewerThanThreeWhenThatIsAllThereIs() {
        List<FactorDto> onlyGood = List.of(f("A", 10), f("B", 2));
        assertThat(explainer.topPositive(onlyGood)).hasSize(2);
        assertThat(explainer.topNegative(onlyGood)).isEmpty();
        assertThat(explainer.summary(820, ScoreBand.EXCELLENT, onlyGood)).contains("No factor pulled your score down");
    }

    @Test
    void summaryNamesStrongestAndWeakestFactor() {
        assertThat(explainer.summary(640, ScoreBand.FAIR, factors))
                .startsWith("FairScore 640 (Fair).")
                .contains("Strongest point: b reason")
                .contains("Biggest drag: f reason");
    }

    @Test
    void recommendationCombinesBandAndAffordability() {
        assertThat(explainer.recommendation(ScoreBand.EXCELLENT, true)).isEqualTo("APPROVE");
        assertThat(explainer.recommendation(ScoreBand.GOOD, true)).isEqualTo("APPROVE");
        assertThat(explainer.recommendation(ScoreBand.FAIR, true)).isEqualTo("REVIEW");
        assertThat(explainer.recommendation(ScoreBand.RISKY, true)).isEqualTo("DECLINE");
        assertThat(explainer.recommendation(ScoreBand.EXCELLENT, false)).isEqualTo("DECLINE");
    }
}
