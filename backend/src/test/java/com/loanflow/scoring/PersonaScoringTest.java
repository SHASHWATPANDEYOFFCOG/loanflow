package com.loanflow.scoring;

import com.loanflow.TestFixtures;
import com.loanflow.dto.FactorDto;
import com.loanflow.entity.ScoreBand;
import com.loanflow.service.EmiCalculator;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The three demo personas must land in the bands the demo story depends on. */
class PersonaScoringTest {

    private final ScoringProperties props = TestFixtures.scoringProperties();
    private final StatementParser parser = new StatementParser();
    private final TransactionCategorizer categorizer = new TransactionCategorizer(props, List.of());
    private final CashFlowSignalCalculator calculator = new CashFlowSignalCalculator();
    private final FairScoreScorer scorer = new FairScoreScorer(props, new FactorNarrator());
    private final FairScoreExplainer explainer = new FairScoreExplainer();
    private final EmiCalculator emi = new EmiCalculator();

    private ScoreComputation score(String persona, long amount, String rate, int tenure) throws IOException {
        try (InputStream in = new ClassPathResource("samples/" + persona + "_statement.csv").getInputStream()) {
            CashFlowSignals signals = calculator.compute(categorizer.categorizeAll(parser.parse(in)));
            BigDecimal proposedEmi = emi.emi(BigDecimal.valueOf(amount), new BigDecimal(rate), tenure);
            ScoreComputation result = scorer.score(ScoringInput.of(signals, proposedEmi, null));
            System.out.printf("%-8s score=%d band=%s income=%s cv=%.3f%n", persona, result.score(), result.band(),
                    signals.averageMonthlyIncome(), signals.incomeCoefficientOfVariation());
            return result;
        }
    }

    @Test
    void priyaSalariedSteadyIsGoodOrExcellent() throws IOException {
        ScoreComputation r = score("priya", 800000, "9.25", 60);
        assertThat(r.band()).isIn(ScoreBand.EXCELLENT, ScoreBand.GOOD);
        assertThat(explainer.topNegative(r.factors())).isEmpty();
    }

    @Test
    void arjunGigWorkerWithoutBureauHistoryIsGood() throws IOException {
        ScoreComputation r = score("arjun", 100000, "12.50", 24);
        assertThat(r.band()).isEqualTo(ScoreBand.GOOD);
        assertThat(explainer.topPositive(r.factors())).extracting(FactorDto::key)
                .contains(FactorKey.INCOME_CONSISTENCY.name(), FactorKey.BOUNCES.name());
        FactorDto consistency = r.factors().stream().filter(f -> f.key().equals("INCOME_CONSISTENCY")).findFirst().orElseThrow();
        assertThat(consistency.reason()).isEqualTo("You received income in all 6 months, even though the amount varied");
    }

    @Test
    void karthikIrregularWithBouncesAndBettingIsRisky() throws IOException {
        ScoreComputation r = score("karthik", 300000, "12.50", 36);
        assertThat(r.band()).isEqualTo(ScoreBand.RISKY);
        List<FactorDto> negatives = explainer.topNegative(r.factors());
        assertThat(negatives).hasSize(3);
        assertThat(r.factors()).filteredOn(f -> f.key().equals("BOUNCES"))
                .singleElement()
                .satisfies(f -> assertThat(f.reason()).isEqualTo("4 payment bounces in the last 6 months lowered your score"));
    }

    @Test
    void contributionsAddUpToTheScore() throws IOException {
        for (String persona : List.of("priya", "arjun", "karthik")) {
            ScoreComputation r = score(persona, 200000, "12.50", 36);
            double sum = r.factors().stream().mapToDouble(FactorDto::contribution).sum();
            assertThat(Math.abs(FairScoreScorer.NEUTRAL_SCORE + sum - r.score())).isLessThanOrEqualTo(1.0);
        }
    }
}
