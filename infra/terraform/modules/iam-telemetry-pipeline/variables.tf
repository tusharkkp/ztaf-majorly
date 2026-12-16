variable "project_prefix" {
  description = "Naming prefix for ZTAF telemetry resources"
  type        = string
  default     = "ztaf"
}

variable "log_retention_days" {
  description = "Days to retain CloudTrail logs in S3 before automatic expiration"
  type        = number
  default     = 7
}

variable "jit_role_arns" {
  description = "ARNs of target IAM roles that ZTAF is permitted to assume for JIT federated console URLs"
  type        = list(string)
  default     = []
}

variable "trusted_principal_arn" {
  description = "Optional AWS principal ARN (e.g., admin user/role) allowed to assume the ZTAF service role. Defaults to current account root."
  type        = string
  default     = ""
}

variable "tags" {
  description = "Common resource tags"
  type        = map(string)
  default     = {}
}
