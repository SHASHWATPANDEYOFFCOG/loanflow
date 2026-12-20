package com.loanflow.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "rejection_reasons")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RejectionReason {

    @Id
    @Column(length = 40)
    private String code;

    @Column(name = "officer_text", nullable = false, length = 300)
    private String officerText;

    @Column(name = "applicant_friendly_text", nullable = false, length = 500)
    private String applicantFriendlyText;

    @Column(name = "improvement_tip", nullable = false, length = 500)
    private String improvementTip;
}
