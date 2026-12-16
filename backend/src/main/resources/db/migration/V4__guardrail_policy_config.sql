CREATE TABLE IF NOT EXISTS guardrail_policies (
    id                      BIGSERIAL PRIMARY KEY,
    mode                    VARCHAR(32) NOT NULL,
    auto_remediate_max_risk INTEGER NOT NULL DEFAULT 75,
    updated_by              VARCHAR(128),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO guardrail_policies (mode, auto_remediate_max_risk, updated_by)
SELECT 'HITL_APPROVAL', 75, 'system-init'
WHERE NOT EXISTS (SELECT 1 FROM guardrail_policies);

ALTER TABLE remediation_actions
    ADD COLUMN IF NOT EXISTS rejected_reason TEXT;
