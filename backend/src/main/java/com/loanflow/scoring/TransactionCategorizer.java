package com.loanflow.scoring;

import com.loanflow.entity.TransactionCategory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class TransactionCategorizer {

    /** Most specific signals first: a bounce charge mentioning "EMI" must count as a bounce, not an EMI. */
    static final List<TransactionCategory> PRIORITY = List.of(
            TransactionCategory.BOUNCE_PENALTY,
            TransactionCategory.BETTING,
            TransactionCategory.SALARY,
            TransactionCategory.GIG_INCOME,
            TransactionCategory.EMI,
            TransactionCategory.RENT,
            TransactionCategory.UTILITY,
            TransactionCategory.SAVINGS_INVESTMENT,
            TransactionCategory.UPI_INCOME);

    private final List<CategoryRule> rules;

    public TransactionCategorizer(ScoringProperties properties, List<CategoryRule> extraRules) {
        List<CategoryRule> all = new ArrayList<>(extraRules);
        Map<TransactionCategory, List<String>> keywords = properties.categories() == null ? Map.of() : properties.categories();
        for (int i = 0; i < PRIORITY.size(); i++) {
            TransactionCategory category = PRIORITY.get(i);
            List<String> words = keywords.getOrDefault(category, List.of());
            if (!words.isEmpty()) {
                all.add(new KeywordCategoryRule(category, words, (i + 1) * 10));
            }
        }
        all.sort(Comparator.comparingInt(CategoryRule::order));
        this.rules = List.copyOf(all);
    }

    public TransactionCategory categorize(ParsedTransaction transaction) {
        for (CategoryRule rule : rules) {
            Optional<TransactionCategory> match = rule.match(transaction);
            if (match.isPresent()) {
                return match.get();
            }
        }
        return TransactionCategory.OTHER;
    }

    public List<CategorizedTransaction> categorizeAll(List<ParsedTransaction> transactions) {
        return transactions.stream().map(t -> CategorizedTransaction.of(t, categorize(t))).toList();
    }
}
