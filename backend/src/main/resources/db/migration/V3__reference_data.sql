-- Loan products, rejection reason catalogue and SLA policies.

INSERT INTO loan_products (name, description, interest_rate, min_amount, max_amount, min_tenure_months, max_tenure_months, active, created_at, updated_at) VALUES
('Home Loan', 'Buy, build or renovate your home with long tenures and the lowest rates.', 8.50, 500000, 10000000, 60, 360, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('Personal Loan', 'Unsecured funds for medical needs, weddings, travel or a business top-up.', 12.50, 50000, 2500000, 12, 60, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('Car Loan', 'Finance a new or pre-owned car with up to 100% on-road funding.', 9.25, 100000, 5000000, 12, 84, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('Education Loan', 'Tuition, hostel and course fees in India or abroad, with a moratorium.', 10.00, 50000, 4000000, 12, 120, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO rejection_reasons (code, officer_text, applicant_friendly_text, improvement_tip) VALUES
('HIGH_EMI_BURDEN', 'Proposed EMI exceeds the permitted share of monthly income.',
 'The monthly instalment for this loan would take up too large a share of your income.',
 'Try a smaller amount or a longer tenure, or add a co-applicant. The "Path to Yes" options below show exact numbers.'),
('IRREGULAR_INCOME', 'Income credits are missing in several months or vary too sharply.',
 'Your income was missing in some months, so we could not be confident about regular repayments.',
 'Receive your earnings into this account every month for the next 3 months and re-apply. Regularity matters more than size.'),
('FREQUENT_BOUNCES', 'Multiple payment bounces or penalty charges in the statement period.',
 'Several payments from your account bounced in the last few months.',
 'Keep a small buffer in your account before auto-debit dates. Three bounce-free months will noticeably improve your FairScore.'),
('INSUFFICIENT_DOCS', 'Mandatory documents missing or unreadable.',
 'We could not verify your application because some documents were missing or unclear.',
 'Upload a clear ID proof and the latest 6-month bank statement, then resubmit.'),
('RISKY_SPENDING', 'Significant spend on betting or gaming platforms.',
 'A noticeable part of your spending went to betting or gaming apps.',
 'Reducing gaming and betting spends below 2% of income for 3 months will lift your score.'),
('LOW_SAVINGS', 'Spending consistently exceeds income; no repayment buffer.',
 'Your spending was close to or higher than your income, leaving little room for an EMI.',
 'Aim to keep at least 10% of your monthly income unspent, for example through a small recurring deposit.'),
('POLICY_LIMIT', 'Request falls outside current product policy.',
 'This request falls outside what the selected loan product currently allows.',
 'Check the product limits shown in the application form or choose a different product.');

INSERT INTO sla_policies (status, max_hours) VALUES
('SUBMITTED', 24),
('UNDER_REVIEW', 48),
('OFFICER_APPROVED', 24),
('MANAGER_APPROVED', 48);
