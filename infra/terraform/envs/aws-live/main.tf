locals {
  common_tags = {
    Project   = "ztaf"
    ManagedBy = "terraform"
    Scope     = "aws-iam-zero-trust"
  }
}

module "iam_demo_targets" {
  source = "../../modules/iam-demo-targets"

  project_prefix               = var.project_prefix
  trusted_principal_arn        = var.trusted_principal_arn
  enable_demo_misconfiguration = var.enable_demo_misconfiguration
  tags                         = local.common_tags
}

module "iam_telemetry_pipeline" {
  source = "../../modules/iam-telemetry-pipeline"

  project_prefix        = var.project_prefix
  log_retention_days    = var.log_retention_days
  jit_role_arns         = module.iam_demo_targets.jit_role_arns
  trusted_principal_arn = var.trusted_principal_arn
  tags                  = local.common_tags
}
