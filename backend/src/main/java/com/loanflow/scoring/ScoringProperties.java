package com.loanflow.scoring;

import com.loanflow.entity.TransactionCategory;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "loanflow.scoring")
public record ScoringProperties(
        String modelVersion,
        Map<FactorKey, Double> weights,
        Bands bands,
        Map<TransactionCategory, List<String>> categories) {

    public record Bands(int excellent, int good, int fair) {}

    public double weight(FactorKey key) {
        return weights.getOrDefault(key, 0.0);
    }

    public double totalWeight() {
        return weights.values().stream().mapToDouble(Double::doubleValue).sum();
    }
}
