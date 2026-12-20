package com.loanflow.service;

import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.Role;
import com.loanflow.entity.User;
import com.loanflow.event.LoanStatusChangedEvent;
import com.loanflow.repository.RejectionReasonRepository;
import com.loanflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Turns a status change into in-app notifications and an applicant email. */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationDispatcher {

    private static final DateTimeFormatter DECISION_DATE =
            DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    private final NotificationService notificationService;
    private final EmailService emailService;
    private final UserRepository userRepository;
    private final RejectionReasonRepository rejectionReasonRepository;

    public void dispatch(LoanStatusChangedEvent e) {
        try {
            Message msg = applicantMessage(e);
            notificationService.create(e.applicantId(), e.applicationId(), msg.title(), msg.body());
            emailService.send(e.applicantEmail(), "LoanFlow " + e.applicationNumber() + ": " + msg.title(),
                    "Hi " + e.applicantName() + ",\n\n" + msg.body() + "\n\nTeam LoanFlow");

            if (e.toStatus() == LoanStatus.SUBMITTED && e.fromStatus() == LoanStatus.MORE_INFO_REQUIRED
                    && e.assignedOfficerId() != null) {
                notificationService.create(e.assignedOfficerId(), e.applicationId(), "Applicant responded",
                        e.applicationNumber() + " was resubmitted with the information you requested.");
            }
            if (e.toStatus() == LoanStatus.OFFICER_APPROVED && e.requiresManagerApproval()) {
                for (User manager : userRepository.findByRoleAndEnabledTrue(Role.MANAGER)) {
                    notificationService.create(manager.getId(), e.applicationId(), "Approval needed",
                            e.applicationNumber() + " was approved by the officer and needs your sign-off.");
                }
            }
        } catch (RuntimeException ex) {
            log.error("Failed to dispatch notifications for {}", e.applicationNumber(), ex);
        }
    }

    private Message applicantMessage(LoanStatusChangedEvent e) {
        String n = e.applicationNumber();
        return switch (e.toStatus()) {
            case DRAFT -> new Message("Draft saved", "Your application " + n + " is saved as a draft.");
            case SUBMITTED -> new Message("Application submitted", "We received " + n + "."
                    + (e.expectedDecisionAt() != null ? " Expect a decision by " + DECISION_DATE.format(e.expectedDecisionAt()) + "." : ""));
            case UNDER_REVIEW -> new Message("Under review", "A loan officer has started reviewing " + n + ".");
            case MORE_INFO_REQUIRED -> new Message("More information needed",
                    "Your officer needs more details on " + n + ": " + e.comment());
            case OFFICER_APPROVED -> e.requiresManagerApproval()
                    ? new Message("Officer approved", n + " was approved by the officer and is with a manager for final sign-off.")
                    : new Message("Loan approved", "Good news! " + n + " is approved and will be disbursed shortly.");
            case MANAGER_APPROVED -> new Message("Loan approved", "Good news! " + n + " is approved and will be disbursed shortly.");
            case DISBURSED -> new Message("Loan disbursed", "The amount for " + n + " has been disbursed to your account.");
            case REJECTED -> rejectionMessage(e);
        };
    }

    private Message rejectionMessage(LoanStatusChangedEvent e) {
        return rejectionReasonRepository.findById(e.rejectionReasonCode() == null ? "" : e.rejectionReasonCode())
                .map(r -> new Message("Decision on your application",
                        "We could not approve " + e.applicationNumber() + " right now. " + r.getApplicantFriendlyText()
                                + " What you can do: " + r.getImprovementTip()))
                .orElse(new Message("Decision on your application",
                        "We could not approve " + e.applicationNumber() + " right now. Open the application to see why and what would change the outcome."));
    }

    private record Message(String title, String body) {}
}
