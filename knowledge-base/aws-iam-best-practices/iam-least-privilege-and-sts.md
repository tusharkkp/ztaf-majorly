# AWS IAM Security Best Practices for Zero Trust

## Prefer Temporary Credentials (STS & Federation) Over Long-Lived Keys
AWS IAM best practices strongly recommend using temporary security credentials via AWS Security Token Service (`sts:AssumeRole` and AWS Console Sign-In Federation) rather than creating long-lived IAM user access keys or static console passwords.

## Grant Least Privilege
Apply the principle of least privilege by granting only the specific permissions required to perform a task. Avoid attaching AWS managed policies such as `AdministratorAccess`, `IAMFullAccess`, or `PowerUserAccess` to IAM users or general-purpose roles.

## Prohibit Wildcard Inline Policies
Inline policies granting `"Effect": "Allow"` with `"Action": "*"` or `"Action": "iam:*"` across `"Resource": "*"` create severe privilege escalation paths (e.g., `iam:AttachUserPolicy`, `iam:PutUserPolicy`, `iam:CreateAccessKey`). These policies must be removed or constrained with permission boundaries.

## Enforce Multi-Factor Authentication (MFA) and Key Hygiene
Every human IAM user with console or privileged access must have MFA enabled. Active IAM access keys should be rotated within 90 days, unused keys deactivated (`UpdateAccessKey` status `Inactive`), and users should never retain multiple active keys simultaneously.

## Use IAM Permission Boundaries as Guardrails
An IAM permission boundary sets the maximum permissions an identity-based policy can grant to an IAM entity. Applying a least-privilege permission boundary contains blast radius during incident response without deleting the underlying identity immediately.
