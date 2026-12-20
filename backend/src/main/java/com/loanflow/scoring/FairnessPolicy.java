package com.loanflow.scoring;

import java.util.List;

/** Attributes FairScore never uses, directly or as a proxy. Shown to applicants and enforced by tests. */
public final class FairnessPolicy {

    public static final List<String> EXCLUDED_ATTRIBUTES =
            List.of("gender", "religion", "caste", "marital status", "pincode");

    private FairnessPolicy() {
    }
}
