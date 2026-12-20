package com.loanflow.service;

import com.loanflow.entity.LoanApplication;
import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.Role;
import com.loanflow.exception.BusinessRuleException;
import com.loanflow.exception.LoanNotFoundException;
import com.loanflow.security.UserPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;

/** Row-level access rules that role-based URL security cannot express. */
@Component
public class LoanAccessGuard {

    public static final Set<LoanStatus> EDITABLE = EnumSet.of(LoanStatus.DRAFT, LoanStatus.MORE_INFO_REQUIRED);

    /** Applicants only see their own applications; others get a 404 so ids cannot be probed. */
    public void requireView(LoanApplication app, UserPrincipal user) {
        if (user.role() == Role.APPLICANT && !app.isOwnedBy(user.id())) {
            throw new LoanNotFoundException(app.getId());
        }
    }

    public void requireOwner(LoanApplication app, UserPrincipal user) {
        if (!app.isOwnedBy(user.id())) {
            throw new AccessDeniedException("Only the applicant can change this application");
        }
    }

    public void requireEditable(LoanApplication app) {
        if (!EDITABLE.contains(app.getStatus())) {
            throw new BusinessRuleException("NOT_EDITABLE",
                    "This application can no longer be changed (status " + app.getStatus() + ")");
        }
    }

    /** An officer may act only on applications assigned to them or not yet assigned to anyone. */
    public void requireOfficerCanAct(LoanApplication app, UserPrincipal user) {
        if (user.role() == Role.LOAN_OFFICER && !officerCanAct(app, user)) {
            throw new AccessDeniedException("This application is assigned to another officer");
        }
    }

    public boolean officerCanAct(LoanApplication app, UserPrincipal user) {
        return app.getAssignedOfficer() == null || app.getAssignedOfficer().getId().equals(user.id());
    }
}
