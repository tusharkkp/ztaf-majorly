# Organizational AWS IAM Zero Trust Policy

## ORG-IAM-01: Zero Standing Administrative Privileges
No IAM user may hold `AdministratorAccess`, `IAMFullAccess`, or `PowerUserAccess` permanently. Any detection of these policies on a non-break-glass user is classified as `CRITICAL` or `HIGH` severity and triggers the `DETACH_MANAGED_POLICY` remediation playbook under `HITL_APPROVAL` (or `AUTO` for designated sandbox targets).

## ORG-IAM-02: Prohibition of Wildcard Inline Policies
Inline policies containing `*`, `*:*`, or `iam:*` allow statements are strictly prohibited (`CRITICAL`). Detected inline wildcard policies trigger `DELETE_INLINE_POLICY`.

## ORG-IAM-03: Access Key Lifecycle & MFA Mandate
Active IAM access keys older than 90 days (`HIGH`) or users holding more than one active key (`MEDIUM`) violate credential hygiene and trigger `DEACTIVATE_ACCESS_KEY`. Human IAM users without MFA (`MEDIUM`) must enable MFA or migrate to JIT Federated AWS Console access.

## ORG-IAM-04: Just-In-Time (JIT) Federated Console Access Guardrails
Temporary console access must use `sts:AssumeRole` scoped to designated `ztaf-demo-*` roles with an inline least-privilege session policy (`IAM_READ_ONLY` or `SECURITY_AUDIT`) and a maximum duration of 60 minutes (3600 seconds). All JIT requests require Human-in-the-Loop (`HITL_APPROVAL`) review by default, and temporary STS credentials/signin tokens must never be persisted to disk or database.

## ORG-IAM-05: Anomalous STS & Privilege Mutation Monitoring
All `AttachUserPolicy`, `PutUserPolicy`, `CreateAccessKey`, and off-hours or untrusted-IP `AssumeRole` events captured via CloudTrail/EventBridge/SQS must undergo automated risk assessment and explainable compliance evaluation citing NIST SP 800-207 and AWS IAM Best Practices.
