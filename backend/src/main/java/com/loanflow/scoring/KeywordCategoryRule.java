package com.loanflow.scoring;

import com.loanflow.entity.TransactionCategory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Matches whole keywords in the transaction description, and only in the money direction the
 * category allows. This is what lets "ZOMATO PAYOUT" (credit) count as gig income while a
 * "ZOMATO ORDER" (debit) is just spending.
 */
public class KeywordCategoryRule implements CategoryRule {

    private final TransactionCategory category;
    private final List<Pattern> patterns;
    private final int order;

    public KeywordCategoryRule(TransactionCategory category, List<String> keywords, int order) {
        this.category = category;
        this.order = order;
        this.patterns = keywords.stream()
                .map(k -> Pattern.compile("(^|[^A-Z0-9])" + Pattern.quote(k.toUpperCase(Locale.ROOT)) + "($|[^A-Z0-9])"))
                .toList();
    }

    @Override
    public Optional<TransactionCategory> match(ParsedTransaction t) {
        if (t.direction() != category.direction()) {
            return Optional.empty();
        }
        String description = t.description().toUpperCase(Locale.ROOT);
        return patterns.stream().anyMatch(p -> p.matcher(description).find()) ? Optional.of(category) : Optional.empty();
    }

    @Override
    public int order() {
        return order;
    }

    public TransactionCategory category() {
        return category;
    }
}
