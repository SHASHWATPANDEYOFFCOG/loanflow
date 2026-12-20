package com.loanflow.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "score_audit_log")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScoreAuditLog {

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

    @Column(name = "model_version", nullable = false, length = 30)
    private String modelVersion;

    @Column(name = "input_hash", nullable = false, length = 64)
    private String inputHash;

    @Column(name = "trigger_source", nullable = false, length = 40)
    private String triggerSource;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "computed_by_id")
    private User computedBy;

    @Column(name = "computed_at", nullable = false)
    private Instant computedAt;
}
