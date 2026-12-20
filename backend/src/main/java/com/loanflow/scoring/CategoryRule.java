package com.loanflow.scoring;

import com.loanflow.entity.TransactionCategory;

import java.util.Optional;

/**
 * Strategy for assigning a category to a transaction. Rules are evaluated in {@link #order()};
 * the first match wins. Add a category by adding a keyword list in application.yml, or by
 * registering another {@code CategoryRule} bean for logic that keywords cannot express.
 */
public interface CategoryRule {

    Optional<TransactionCategory> match(ParsedTransaction transaction);

    int order();
}
