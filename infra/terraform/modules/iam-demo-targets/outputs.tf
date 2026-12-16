output "jit_readonly_role_arn" {
  description = "ARN of the JIT ReadOnly target role"
  value       = aws_iam_role.jit_readonly.arn
}

output "jit_security_audit_role_arn" {
  description = "ARN of the JIT SecurityAudit target role"
  value       = aws_iam_role.jit_security_audit.arn
}

output "jit_role_arns" {
  description = "List of all JIT target role ARNs"
  value = [
    aws_iam_role.jit_readonly.arn,
    aws_iam_role.jit_security_audit.arn,
  ]
}

output "least_privilege_boundary_arn" {
  description = "ARN of the ZTAF least-privilege permission boundary policy"
  value       = aws_iam_policy.least_privilege_boundary.arn
}

output "demo_user_arn" {
  description = "ARN of the safe demo IAM user"
  value       = aws_iam_user.demo_user.arn
}
