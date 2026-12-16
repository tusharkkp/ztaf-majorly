# ZTAF — Agentic AI for AWS IAM Zero Trust Security Architecture

Core MVP implementation of [PS.md](PS.md): an **Agentic AI Zero Trust Security Framework** scoped to **AWS IAM** and **Just-In-Time (JIT) Federated AWS Console Access** ("never trust, always verify").

## Tech Stack

- **Frontend:** React + TypeScript + Vite + Tailwind CSS (`frontend/`)
- **Backend:** Spring Boot 3.4.5 + Java 21 + Maven + Flyway (`backend/`)
- **Database & Vector Store:** PostgreSQL 16 + `pgvector` (`docker-compose.yml`)
- **AI & RAG:** Google Gemini API (`generateContent` structured JSON) + OpenRouter Embeddings (`pgvector` cosine similarity)
- **Infrastructure as Code:** Terraform (`infra/terraform/`) targeting a live AWS account (CloudTrail, S3 log bucket with 7-day expiration, EventBridge IAM/STS rules, SQS + DLQ, least-privilege ZTAF role, and `ztaf-demo-*` JIT/target IAM resources)
- **Default Guardrail:** `HITL_APPROVAL` (Human-in-the-Loop approval before mutating AWS IAM or issuing JIT Federated URLs, with a UI toggle for `AUTO_REMEDIATE` and `OBSERVE_ONLY`)

---

## Quickstart

### 1. Configure Environment Variables

Copy `.env.example` to `.env` and fill in your credentials:

```powershell
Copy-Item .env.example .env
```

Required for full live AI + AWS features:
- `GEMINI_API_KEY` (Google Gemini API key)
- `OPENROUTER_API_KEY` (OpenRouter API key for embeddings)
- `AWS_REGION` (default `us-east-1` recommended so CloudTrail captures global IAM/STS events)
- `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` (or configured AWS CLI profile)

> **Offline resilience:** If `GEMINI_API_KEY` or `OPENROUTER_API_KEY` is omitted during local testing, the backend falls back to deterministic Zero Trust agent reasoning and PostgreSQL keyword search.

### 2. Start PostgreSQL (`pgvector`)

```powershell
docker compose up -d
```

### 3. Deploy AWS IAM Infrastructure with Terraform (Live AWS Account)

```powershell
cd infra\terraform\envs\aws-live
Copy-Item terraform.tfvars.example terraform.tfvars
terraform init
terraform plan
terraform apply
```

Copy the `sqs_queue_url` and `least_privilege_boundary_arn` outputs into `.env` (`ZTAF_SQS_QUEUE_URL` and `ZTAF_LEAST_PRIVILEGE_BOUNDARY_ARN`).

### 4. Start the Spring Boot Backend

```powershell
cd backend
mvn spring-boot:run
```

Backend starts on `http://localhost:8080` and automatically applies Flyway migrations `V1`–`V4`.

### 5. Start the React Frontend

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`.

---

## Core MVP Demo Walkthrough

1. **Sync RAG Knowledge Base (`RAG Knowledge Base` tab):** Click **Sync `knowledge-base/`** to chunk and embed NIST SP 800-207, AWS IAM Best Practices, and Organizational Policies into `pgvector`.
2. **Scan Live AWS IAM Posture (`IAM Overview` tab):** Click **Scan Live AWS IAM** to inspect MFA, managed/inline policies, and access key hygiene.
3. **Simulate IAM Escalation & Inspect Explainable AI Trace (`IAM Simulator` → `Incidents & AI Trace`):**
   - Trigger **Attach AdministratorAccess** or **Put Wildcard Inline Policy (`*:*`)**.
   - Open **Incidents & AI Trace** to view the 4-stage reasoning timeline (`IdentityThreatAgent` → `ContinuousRiskAgent` → `ComplianceRagAgent` → `DecisionRemediationAgent`) and cited NIST/AWS/Org policy snippets.
4. **Approve IAM Remediation (`HITL Remediations` tab):** Approve the proposed playbook (e.g., `DETACH_MANAGED_POLICY` on `ztaf-demo-user`) and inspect the before/after AWS IAM state audit.
5. **Issue a Time-Limited Federated AWS Console URL (`JIT Federated URL` tab):**
   - Request temporary access to `ztaf-demo-readonly-role` or `ztaf-demo-security-audit-role`.
   - Click **Approve & Issue URL** to execute `sts:AssumeRole` with a scoped inline session policy and launch the generated **Federated AWS Console URL**.

---

## Automated Verification Commands

```powershell
# Backend unit & WebMvc tests
cd backend; mvn test

# Frontend TypeScript check, Vite build & linter
cd frontend; npm run build; npm run lint

# Terraform formatting & validation
cd infra\terraform; terraform fmt -check -recursive
cd infra\terraform\envs\aws-live; terraform init -backend=false; terraform validate
```
