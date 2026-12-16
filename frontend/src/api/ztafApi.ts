export type HealthStatus = {
  status: string
  service: string
  scope: string
  defaultGuardrailMode: string
  awsRegion: string
  timestamp: string
}

export type IamPostureFinding = {
  resourceType: string
  resourceName: string
  resourceArn: string
  severity: string
  title: string
  description: string
  recommendedPlaybook: string
}

export type IamPostureSnapshot = {
  scannedAt: string
  awsRegion: string
  totalUsers: number
  totalRoles: number
  trustScore: number
  findings: IamPostureFinding[]
}

export type SecurityEventDto = {
  id: number
  eventSource: string
  eventName: string
  actorArn: string | null
  targetArn: string | null
  sourceIp: string | null
  rawPayload: string
  receivedAt: string
}

export type FederatedSessionDto = {
  id: number
  requester: string
  roleArn: string
  durationSec: number
  riskScore: number
  status: string
  rationale: string | null
  sessionName: string | null
  justification: string | null
  scopedPolicy: string | null
  approvedBy: string | null
  rejectedReason: string | null
  expiresAt: string | null
  createdAt: string
}

export type FederatedSessionIssueResponse = {
  session: FederatedSessionDto
  federatedUrl: string
}

export type KnowledgeChunkSummary = {
  id: number
  sourceName: string
  standardName: string
  sectionTitle: string
  content: string
  hasEmbedding: boolean
  createdAt: string
}

export type IngestionReport = {
  filesProcessed: number
  chunksProcessed: number
  chunksEmbedded: number
  embeddingApiUsed: boolean
  message: string
}

export type PolicyCitation = {
  chunkId: number
  sourceName: string
  standardName: string
  sectionTitle: string
  snippet: string
  similarityScore: number
}

export type RagQueryResponse = {
  query: string
  retrievalMode: string
  citations: PolicyCitation[]
  synthesizedAnswer: string | null
}

export type GuardrailPolicyDto = {
  mode: 'OBSERVE_ONLY' | 'HITL_APPROVAL' | 'AUTO_REMEDIATE'
  autoRemediateMaxRisk: number
  updatedBy: string | null
  updatedAt: string
}

export type RemediationActionDto = {
  id: number
  findingId: number
  playbookName: string
  parameters: string
  guardrailMode: string
  status: string
  beforeState: string | null
  afterState: string | null
  approvedBy: string | null
  rejectedReason: string | null
  executedAt: string | null
  createdAt: string
}

export type AgentReasoningStepDto = {
  id: number
  agentName: string
  stepOrder: number
  decision: string | null
  rationale: string
  citations: PolicyCitation[]
  createdAt: string
}

export type IncidentSummaryDto = {
  id: number
  eventId: number | null
  title: string
  severity: string
  riskScore: number
  status: string
  summary: string
  createdAt: string
}

export type DashboardSummaryDto = {
  guardrailMode: string
  autoRemediateMaxRisk: number
  totalEvents: number
  openIncidents: number
  criticalIncidents: number
  pendingRemediations: number
  executedRemediations: number
  pendingFederatedSessions: number
  activeFederatedSessions: number
  indexedKnowledgeChunks: number
}

export type IncidentDetailDto = {
  finding: IncidentSummaryDto
  reasoningSteps: AgentReasoningStepDto[]
  remediations: RemediationActionDto[]
  event: SecurityEventDto | null
}

async function parseJsonOrThrow<T>(res: Response): Promise<T> {
  const body = await res.json().catch(() => ({}))
  if (!res.ok) {
    throw new Error(body.detail || body.error || `HTTP ${res.status}`)
  }
  return body as T
}

export const ztafApi = {
  async getHealth(): Promise<HealthStatus> {
    const res = await fetch('/api/v1/health')
    return parseJsonOrThrow<HealthStatus>(res)
  },

  async getDashboardSummary(): Promise<DashboardSummaryDto> {
    const res = await fetch('/api/v1/dashboard/summary')
    return parseJsonOrThrow<DashboardSummaryDto>(res)
  },

  async scanIamPosture(): Promise<IamPostureSnapshot> {
    const res = await fetch('/api/v1/iam/scan', { method: 'POST' })
    return parseJsonOrThrow<IamPostureSnapshot>(res)
  },

  async listTelemetryEvents(): Promise<SecurityEventDto[]> {
    const res = await fetch('/api/v1/telemetry/events')
    return parseJsonOrThrow<SecurityEventDto[]>(res)
  },

  async simulateTelemetry(payload: {
    scenario: string
    targetUser?: string
    actorArn?: string
    sourceIp?: string
  }): Promise<SecurityEventDto> {
    const res = await fetch('/api/v1/telemetry/simulate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    return parseJsonOrThrow<SecurityEventDto>(res)
  },

  async listFederatedSessions(): Promise<FederatedSessionDto[]> {
    const res = await fetch('/api/v1/federation/sessions')
    return parseJsonOrThrow<FederatedSessionDto[]>(res)
  },

  async requestFederatedAccess(payload: {
    requester: string
    roleArn: string
    durationSeconds: number
    scopePreset: string
    justification: string
  }): Promise<FederatedSessionDto> {
    const res = await fetch('/api/v1/federation/requests', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    return parseJsonOrThrow<FederatedSessionDto>(res)
  },

  async approveFederatedSession(
    id: number,
    actor = 'security-admin'
  ): Promise<FederatedSessionIssueResponse> {
    const res = await fetch(`/api/v1/federation/sessions/${id}/approve`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ actor }),
    })
    return parseJsonOrThrow<FederatedSessionIssueResponse>(res)
  },

  async rejectFederatedSession(
    id: number,
    actor = 'security-admin',
    reason = 'Rejected during HITL review'
  ): Promise<FederatedSessionDto> {
    const res = await fetch(`/api/v1/federation/sessions/${id}/reject`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ actor, reason }),
    })
    return parseJsonOrThrow<FederatedSessionDto>(res)
  },

  async listKnowledgeChunks(): Promise<KnowledgeChunkSummary[]> {
    const res = await fetch('/api/v1/knowledge/chunks')
    return parseJsonOrThrow<KnowledgeChunkSummary[]>(res)
  },

  async ingestKnowledgeDirectory(): Promise<IngestionReport> {
    const res = await fetch('/api/v1/knowledge/ingest', { method: 'POST' })
    return parseJsonOrThrow<IngestionReport>(res)
  },

  async uploadKnowledgePolicy(payload: {
    sourceName: string
    standardName: string
    markdownContent: string
  }): Promise<IngestionReport> {
    const res = await fetch('/api/v1/knowledge/upload', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    return parseJsonOrThrow<IngestionReport>(res)
  },

  async uploadKnowledgePdf(file: File, standardName: string): Promise<IngestionReport> {
    const formData = new FormData()
    formData.append('file', file)
    formData.append('standardName', standardName)
    const res = await fetch('/api/v1/knowledge/upload-pdf', {
      method: 'POST',
      body: formData,
    })
    return parseJsonOrThrow<IngestionReport>(res)
  },

  async queryKnowledgeBase(payload: {
    query: string
    topK?: number
    synthesizeAnswer?: boolean
  }): Promise<RagQueryResponse> {
    const res = await fetch('/api/v1/knowledge/query', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    return parseJsonOrThrow<RagQueryResponse>(res)
  },

  async listIncidents(): Promise<IncidentSummaryDto[]> {
    const res = await fetch('/api/v1/incidents')
    return parseJsonOrThrow<IncidentSummaryDto[]>(res)
  },

  async getIncidentDetail(id: number): Promise<IncidentDetailDto> {
    const res = await fetch(`/api/v1/incidents/${id}`)
    return parseJsonOrThrow<IncidentDetailDto>(res)
  },

  async listRemediations(): Promise<RemediationActionDto[]> {
    const res = await fetch('/api/v1/remediations')
    return parseJsonOrThrow<RemediationActionDto[]>(res)
  },

  async approveRemediation(id: number, actor = 'security-admin'): Promise<RemediationActionDto> {
    const res = await fetch(`/api/v1/remediations/${id}/approve`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ actor }),
    })
    return parseJsonOrThrow<RemediationActionDto>(res)
  },

  async rejectRemediation(
    id: number,
    actor = 'security-admin',
    reason = 'Rejected during HITL review'
  ): Promise<RemediationActionDto> {
    const res = await fetch(`/api/v1/remediations/${id}/reject`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ actor, reason }),
    })
    return parseJsonOrThrow<RemediationActionDto>(res)
  },

  async getGuardrailPolicy(): Promise<GuardrailPolicyDto> {
    const res = await fetch('/api/v1/guardrails')
    return parseJsonOrThrow<GuardrailPolicyDto>(res)
  },

  async updateGuardrailPolicy(payload: {
    mode: 'OBSERVE_ONLY' | 'HITL_APPROVAL' | 'AUTO_REMEDIATE'
    autoRemediateMaxRisk?: number
    updatedBy?: string
  }): Promise<GuardrailPolicyDto> {
    const res = await fetch('/api/v1/guardrails', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    return parseJsonOrThrow<GuardrailPolicyDto>(res)
  },
}
