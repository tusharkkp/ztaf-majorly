data "aws_caller_identity" "current" {}
data "aws_partition" "current" {}

locals {
  trusted_principal = var.trusted_principal_arn != "" ? var.trusted_principal_arn : "arn:${data.aws_partition.current.partition}:iam::${data.aws_caller_identity.current.account_id}:root"
}

data "aws_iam_policy_document" "jit_trust_policy" {
  statement {
    effect  = "Allow"
    actions = ["sts:AssumeRole", "sts:TagSession"]

    principals {
      type        = "AWS"
      identifiers = [local.trusted_principal]
    }
  }
}

# JIT Target Role 1: Read-only AWS console inspection role
resource "aws_iam_role" "jit_readonly" {
  name                 = "${var.project_prefix}-demo-readonly-role"
  assume_role_policy   = data.aws_iam_policy_document.jit_trust_policy.json
  max_session_duration = 3600
  tags                 = var.tags
}

resource "aws_iam_role_policy_attachment" "jit_readonly_attach" {
  role       = aws_iam_role.jit_readonly.name
  policy_arn = "arn:${data.aws_partition.current.partition}:iam::aws:policy/ReadOnlyAccess"
}

# JIT Target Role 2: Security Audit role for IAM compliance inspection
resource "aws_iam_role" "jit_security_audit" {
  name                 = "${var.project_prefix}-demo-security-audit-role"
  assume_role_policy   = data.aws_iam_policy_document.jit_trust_policy.json
  max_session_duration = 3600
  tags                 = var.tags
}

resource "aws_iam_role_policy_attachment" "jit_security_audit_attach" {
  role       = aws_iam_role.jit_security_audit.name
  policy_arn = "arn:${data.aws_partition.current.partition}:iam::aws:policy/SecurityAudit"
}

# Least-privilege permission boundary used by ZTAF remediation playbooks
data "aws_iam_policy_document" "least_privilege_boundary" {
  statement {
    sid       = "AllowReadOnlyInspection"
    effect    = "Allow"
    actions   = ["iam:Get*", "iam:List*", "sts:GetCallerIdentity"]
    resources = ["*"]
  }
}

resource "aws_iam_policy" "least_privilege_boundary" {
  name        = "${var.project_prefix}-demo-least-privilege-boundary"
  description = "Permission boundary applied by ZTAF during IAM containment remediation"
  policy      = data.aws_iam_policy_document.least_privilege_boundary.json
  tags        = var.tags
}

# Safe demo IAM user for testing privilege escalation detection and remediation
resource "aws_iam_user" "demo_user" {
  name          = "${var.project_prefix}-demo-user"
  force_destroy = true
  tags          = var.tags
}

# Optional intentional privilege escalation drift for live testing
resource "aws_iam_user_policy_attachment" "demo_drift_admin" {
  count      = var.enable_demo_misconfiguration ? 1 : 0
  user       = aws_iam_user.demo_user.name
  policy_arn = "arn:${data.aws_partition.current.partition}:iam::aws:policy/AdministratorAccess"
}
