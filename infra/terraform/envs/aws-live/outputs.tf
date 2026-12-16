output "sqs_queue_url" {
  description = "Set this as ZTAF_SQS_QUEUE_URL in .env"
  value       = module.iam_telemetry_pipeline.sqs_queue_url
}

output "cloudtrail_arn" {
  value = module.iam_telemetry_pipeline.cloudtrail_arn
}

output "cloudtrail_bucket_name" {
  value = module.iam_telemetry_pipeline.cloudtrail_bucket_name
}

output "ztaf_service_role_arn" {
  value = module.iam_telemetry_pipeline.ztaf_service_role_arn
}

output "jit_readonly_role_arn" {
  value = module.iam_demo_targets.jit_readonly_role_arn
}

output "jit_security_audit_role_arn" {
  value = module.iam_demo_targets.jit_security_audit_role_arn
}

output "least_privilege_boundary_arn" {
  value = module.iam_demo_targets.least_privilege_boundary_arn
}

output "demo_user_arn" {
  value = module.iam_demo_targets.demo_user_arn
}
