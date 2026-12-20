package com.loanflow.dto;

/**
 * One explainable FairScore factor.
 *
 * @param contribution signed points relative to the neutral score of 600
 * @param impact       POSITIVE, NEGATIVE or NEUTRAL
 */
public record FactorDto(String key, String name, double rawValue, String displayValue, double contribution,
                        String impact, String reason) {
}
