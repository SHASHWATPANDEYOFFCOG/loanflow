package com.loanflow.scoring;

import com.loanflow.dto.FactorDto;
import com.loanflow.entity.ScoreBand;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Picks the factors that matter most to this applicant and summarises the decision. */
@Component
public class FairScoreExplainer {

    public static final int TOP_N = 3;

    public List<FactorDto> topPositive(List<FactorDto> factors) {
        return factors.stream()
                .filter(f -> "POSITIVE".equals(f.impact()))
                .sorted(Comparator.comparingDouble(FactorDto::contribution).reversed())
                .limit(TOP_N)
                .toList();
    }

    public List<FactorDto> topNegative(List<FactorDto> factors) {
        return factors.stream()
                .filter(f -> "NEGATIVE".equals(f.impact()))
                .sorted(Comparator.comparingDouble(FactorDto::contribution))
                .limit(TOP_N)
                .toList();
    }

    public String summary(int score, ScoreBand band, List<FactorDto> factors) {
        List<FactorDto> pos = topPositive(factors);
        List<FactorDto> neg = topNegative(factors);
        StringBuilder sb = new StringBuilder("FairScore ").append(score).append(" (").append(label(band)).append("). ");
        if (!pos.isEmpty()) {
            sb.append("Strongest point: ").append(lowerFirst(pos.get(0).reason())).append(". ");
        }
        if (!neg.isEmpty()) {
            sb.append("Biggest drag: ").append(lowerFirst(neg.get(0).reason())).append('.');
        } else {
            sb.append("No factor pulled your score down.");
        }
        return sb.toString().trim();
    }

    /** Guidance for the officer; the decision itself always stays with a person. */
    public String recommendation(ScoreBand band, boolean eligible) {
        if (!eligible || band == ScoreBand.RISKY) {
            return "DECLINE";
        }
        return band == ScoreBand.FAIR ? "REVIEW" : "APPROVE";
    }

    private static String label(ScoreBand band) {
        return band.name().charAt(0) + band.name().substring(1).toLowerCase(Locale.ROOT);
    }

    private static String lowerFirst(String s) {
        return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
