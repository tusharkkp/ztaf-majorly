variable "project_prefix" {
  description = "Naming prefix for ZTAF demo IAM targets"
  type        = string
  default     = "ztaf"
}

variable "trusted_principal_arn" {
  description = "Optional principal ARN permitted to assume the JIT target roles. Defaults to current AWS account root."
  type        = string
  default     = ""
}

variable "enable_demo_misconfiguration" {
  description = "When true, attaches AdministratorAccess to the demo user so ZTAF detection and remediation can be tested live"
  type        = bool
  default     = false
}

variable "tags" {
  description = "Common resource tags"
  type        = map(string)
  default     = {}
}
