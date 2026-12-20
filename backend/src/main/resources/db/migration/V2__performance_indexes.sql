-- Indexes for the review queue, dashboards and per-user lookups.
-- Kept in their own migration so EXPLAIN ANALYZE can be compared with and without them
-- (see PERFORMANCE.md for the before/after plans).

CREATE INDEX idx_loan_app_status            ON loan_applications (status);
CREATE INDEX idx_loan_app_applicant         ON loan_applications (applicant_id);
CREATE INDEX idx_loan_app_assigned_officer  ON loan_applications (assigned_officer_id);
CREATE INDEX idx_loan_app_created_at        ON loan_applications (created_at);
CREATE INDEX idx_loan_app_status_created    ON loan_applications (status, created_at DESC);
CREATE INDEX idx_loan_app_sla               ON loan_applications (sla_breached, sla_due_at);

CREATE INDEX idx_status_history_application ON application_status_history (application_id, changed_at);
CREATE INDEX idx_notifications_user_read    ON notifications (user_id, is_read, created_at DESC);
CREATE INDEX idx_documents_application      ON documents (application_id);
CREATE INDEX idx_statements_application     ON bank_statements (application_id);
CREATE INDEX idx_statement_txn_statement    ON statement_transactions (statement_id);
CREATE INDEX idx_fair_score_application     ON fair_score_results (application_id);
CREATE INDEX idx_score_audit_computed_at    ON score_audit_log (computed_at DESC);
