ALTER TABLE federated_sessions
    ADD COLUMN session_name    VARCHAR(128),
    ADD COLUMN justification   TEXT,
    ADD COLUMN scoped_policy   JSONB,
    ADD COLUMN approved_by     VARCHAR(128),
    ADD COLUMN rejected_reason TEXT;
