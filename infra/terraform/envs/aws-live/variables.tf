variable "aws_region" {
  description = "AWS region (us-east-1 recommended because IAM & STS CloudTrail events are global in us-east-1)"
  type        = string
  default     = "us-east-1"
}

variable "project_prefix" {
  description = "Resource naming prefix"
  type        = string
  default     = "ztaf"
}

variable "log_retention_days" {
  description = "CloudTrail S3 log retention in days"
  type        = number
  default     = 7
}

variable "trusted_principal_arn" {
  description = "Optional ARN allowed to assume ZTAF service and JIT roles (defaults to current account root)"
  type        = string
  default     = ""
}

variable "enable_demo_misconfiguration" {
  description = "Set true to attach AdministratorAccess to ztaf-demo-user for testing detection & remediation"
  type        = bool
  default     = false
}
