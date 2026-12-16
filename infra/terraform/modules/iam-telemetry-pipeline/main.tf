data "aws_caller_identity" "current" {}
data "aws_partition" "current" {}
data "aws_region" "current" {}

locals {
  trail_name            = "${var.project_prefix}-iam-trail"
  s3_key_prefix         = "cloudtrail"
  trail_arn             = "arn:${data.aws_partition.current.partition}:cloudtrail:${data.aws_region.current.name}:${data.aws_caller_identity.current.account_id}:trail/${local.trail_name}"
  trusted_principal_arn = var.trusted_principal_arn != "" ? var.trusted_principal_arn : "arn:${data.aws_partition.current.partition}:iam::${data.aws_caller_identity.current.account_id}:root"
}

# 1. Private S3 bucket for CloudTrail logs with short lifecycle expiration
resource "aws_s3_bucket" "cloudtrail_logs" {
  bucket        = "${var.project_prefix}-cloudtrail-logs-${data.aws_caller_identity.current.account_id}"
  force_destroy = true
  tags          = var.tags
}

resource "aws_s3_bucket_public_access_block" "cloudtrail_logs" {
  bucket                  = aws_s3_bucket.cloudtrail_logs.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_lifecycle_configuration" "cloudtrail_logs" {
  bucket = aws_s3_bucket.cloudtrail_logs.id

  rule {
    id     = "expire-cloudtrail-logs"
    status = "Enabled"

    filter {
      prefix = "${local.s3_key_prefix}/"
    }

    expiration {
      days = var.log_retention_days
    }
  }
}

data "aws_iam_policy_document" "cloudtrail_s3_policy" {
  statement {
    sid    = "AWSCloudTrailAclCheck"
    effect = "Allow"

    principals {
      type        = "Service"
      identifiers = ["cloudtrail.amazonaws.com"]
    }

    actions   = ["s3:GetBucketAcl"]
    resources = [aws_s3_bucket.cloudtrail_logs.arn]

    condition {
      test     = "StringEquals"
      variable = "aws:SourceArn"
      values   = [local.trail_arn]
    }
  }

  statement {
    sid    = "AWSCloudTrailWrite"
    effect = "Allow"

    principals {
      type        = "Service"
      identifiers = ["cloudtrail.amazonaws.com"]
    }

    actions   = ["s3:PutObject"]
    resources = ["${aws_s3_bucket.cloudtrail_logs.arn}/${local.s3_key_prefix}/AWSLogs/${data.aws_caller_identity.current.account_id}/*"]

    condition {
      test     = "StringEquals"
      variable = "s3:x-amz-acl"
      values   = ["bucket-owner-full-control"]
    }

    condition {
      test     = "StringEquals"
      variable = "aws:SourceArn"
      values   = [local.trail_arn]
    }
  }
}

resource "aws_s3_bucket_policy" "cloudtrail_logs" {
  bucket = aws_s3_bucket.cloudtrail_logs.id
  policy = data.aws_iam_policy_document.cloudtrail_s3_policy.json
}

# 2. CloudTrail capturing global IAM & STS management events
resource "aws_cloudtrail" "iam_trail" {
  depends_on = [aws_s3_bucket_policy.cloudtrail_logs]

  name                          = local.trail_name
  s3_bucket_name                = aws_s3_bucket.cloudtrail_logs.id
  s3_key_prefix                 = local.s3_key_prefix
  include_global_service_events = true
  is_multi_region_trail         = false
  enable_log_file_validation    = true
  tags                          = var.tags
}

# 3. SQS Dead-Letter Queue & Main Telemetry Queue
resource "aws_sqs_queue" "iam_events_dlq" {
  name                      = "${var.project_prefix}-iam-events-dlq"
  message_retention_seconds = 604800
  tags                      = var.tags
}

resource "aws_sqs_queue" "iam_events" {
  name                       = "${var.project_prefix}-iam-events"
  visibility_timeout_seconds = 60
  message_retention_seconds  = 345600
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.iam_events_dlq.arn
    maxReceiveCount     = 3
  })
  tags = var.tags
}

# 4. EventBridge rule filtering IAM & STS security events
resource "aws_cloudwatch_event_rule" "iam_sts_events" {
  name        = "${var.project_prefix}-iam-sts-events"
  description = "Captures AWS IAM mutations, STS AssumeRole, and Console Sign-In events for ZTAF"

  event_pattern = jsonencode({
    source = ["aws.iam", "aws.sts", "aws.signin"]
    detail-type = [
      "AWS API Call via CloudTrail",
      "AWS Console Sign In via CloudTrail"
    ]
    detail = {
      eventName = [
        "AttachUserPolicy",
        "AttachRolePolicy",
        "DetachUserPolicy",
        "DetachRolePolicy",
        "PutUserPolicy",
        "PutRolePolicy",
        "DeleteUserPolicy",
        "CreateUser",
        "CreateAccessKey",
        "UpdateAccessKey",
        "DeleteAccessKey",
        "CreateLoginProfile",
        "AssumeRole",
        "ConsoleLogin"
      ]
    }
  })

  tags = var.tags
}

resource "aws_cloudwatch_event_target" "sqs_target" {
  rule      = aws_cloudwatch_event_rule.iam_sts_events.name
  target_id = "ztaf-iam-sqs"
  arn       = aws_sqs_queue.iam_events.arn
}

data "aws_iam_policy_document" "sqs_eventbridge_policy" {
  statement {
    sid    = "AllowEventBridgeSendMessage"
    effect = "Allow"

    principals {
      type        = "Service"
      identifiers = ["events.amazonaws.com"]
    }

    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.iam_events.arn]

    condition {
      test     = "ArnEquals"
      variable = "aws:SourceArn"
      values   = [aws_cloudwatch_event_rule.iam_sts_events.arn]
    }
  }
}

resource "aws_sqs_queue_policy" "iam_events" {
  queue_url = aws_sqs_queue.iam_events.id
  policy    = data.aws_iam_policy_document.sqs_eventbridge_policy.json
}

# 5. Least-Privilege Service Role & Policy for the ZTAF Spring Boot Backend
data "aws_iam_policy_document" "ztaf_assume_role" {
  statement {
    effect  = "Allow"
    actions = ["sts:AssumeRole"]

    principals {
      type        = "AWS"
      identifiers = [local.trusted_principal_arn]
    }
  }
}

data "aws_iam_policy_document" "ztaf_backend_permissions" {
  statement {
    sid    = "IamPostureReadOnly"
    effect = "Allow"
    actions = [
      "iam:GetUser",
      "iam:GetUserPolicy",
      "iam:GetRole",
      "iam:GetRolePolicy",
      "iam:GetPolicy",
      "iam:GetPolicyVersion",
      "iam:ListUsers",
      "iam:ListRoles",
      "iam:ListPolicies",
      "iam:ListAttachedUserPolicies",
      "iam:ListAttachedRolePolicies",
      "iam:ListUserPolicies",
      "iam:ListRolePolicies",
      "iam:ListAccessKeys",
      "iam:ListMFADevices",
      "iam:GetAccessKeyLastUsed"
    ]
    resources = ["*"]
  }

  statement {
    sid    = "SqsTelemetryConsume"
    effect = "Allow"
    actions = [
      "sqs:ReceiveMessage",
      "sqs:DeleteMessage",
      "sqs:GetQueueAttributes"
    ]
    resources = [aws_sqs_queue.iam_events.arn]
  }

  # Allow-listed IAM remediation restricted to project-prefixed demo targets for safety
  statement {
    sid    = "AllowListedIamRemediationOnDemoTargets"
    effect = "Allow"
    actions = [
      "iam:DetachUserPolicy",
      "iam:DetachRolePolicy",
      "iam:DeleteUserPolicy",
      "iam:UpdateAccessKey",
      "iam:PutUserPermissionsBoundary"
    ]
    resources = [
      "arn:${data.aws_partition.current.partition}:iam::${data.aws_caller_identity.current.account_id}:user/${var.project_prefix}-demo-*",
      "arn:${data.aws_partition.current.partition}:iam::${data.aws_caller_identity.current.account_id}:role/${var.project_prefix}-demo-*"
    ]
  }

  dynamic "statement" {
    for_each = length(var.jit_role_arns) > 0 ? [1] : []
    content {
      sid       = "JitFederationAssumeRole"
      effect    = "Allow"
      actions   = ["sts:AssumeRole", "sts:TagSession"]
      resources = var.jit_role_arns
    }
  }
}

resource "aws_iam_role" "ztaf_service_role" {
  name               = "${var.project_prefix}-service-role"
  assume_role_policy = data.aws_iam_policy_document.ztaf_assume_role.json
  tags               = var.tags
}

resource "aws_iam_policy" "ztaf_service_policy" {
  name        = "${var.project_prefix}-service-policy"
  description = "Least-privilege permissions for ZTAF IAM posture scanning, SQS telemetry, remediation, and JIT STS federation"
  policy      = data.aws_iam_policy_document.ztaf_backend_permissions.json
  tags        = var.tags
}

resource "aws_iam_role_policy_attachment" "ztaf_service_attach" {
  role       = aws_iam_role.ztaf_service_role.name
  policy_arn = aws_iam_policy.ztaf_service_policy.arn
}
