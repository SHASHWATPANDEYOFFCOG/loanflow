package com.loanflow.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * One FairScore assessment. Factors and signals are stored as JSON so the exact explanation shown
 * to the applicant can always be reproduced, together with the model version and an input hash.
 */
@Entity
@Table(name = "fair_score_results")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FairScoreResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private LoanApplication application;

    @Column(nullable = false)
    private int score;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ScoreBand band;

    @Column(nullable = false, length = 10000)
    private String factors;

    @Column(nullable = false, length = 4000)
    private String signals;

    @Column(name = "model_version", nullable = false, length = 30)
    private String modelVersion;

    @Column(name = "input_hash", nullable = false, length = 64)
    private String inputHash;

    @Column(name = "computed_at", nullable = false)
    private Instant computedAt;
}
