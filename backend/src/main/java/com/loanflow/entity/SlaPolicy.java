package com.loanflow.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "sla_policies")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SlaPolicy {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private LoanStatus status;

    @Column(name = "max_hours", nullable = false)
    private int maxHours;
}
