output "cloudtrail_arn" {
  description = "ARN of the ZTAF CloudTrail"
  value       = aws_cloudtrail.iam_trail.arn
}

output "cloudtrail_bucket_name" {
  description = "S3 bucket storing CloudTrail logs"
  value       = aws_s3_bucket.cloudtrail_logs.bucket
}

output "sqs_queue_url" {
  description = "SQS queue URL for Spring Boot telemetry consumption"
  value       = aws_sqs_queue.iam_events.url
}

output "sqs_queue_arn" {
  description = "SQS queue ARN"
  value       = aws_sqs_queue.iam_events.arn
}

output "ztaf_service_role_arn" {
  description = "ARN of the least-privilege ZTAF service role"
  value       = aws_iam_role.ztaf_service_role.arn
}

output "ztaf_service_policy_arn" {
  description = "ARN of the ZTAF service IAM policy"
  value       = aws_iam_policy.ztaf_service_policy.arn
}
