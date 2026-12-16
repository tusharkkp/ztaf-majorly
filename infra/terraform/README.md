# Terraform Infrastructure (`infra/terraform/`)

Will contain:
- `modules/iam-telemetry-pipeline/`: CloudTrail + S3 log bucket + EventBridge (IAM/STS) + SQS/DLQ + ZTAF IAM Role
- `modules/iam-demo-targets/`: Target JIT roles & safe test IAM user/policy fixtures
- `envs/aws-live/`: Live AWS deployment configuration
