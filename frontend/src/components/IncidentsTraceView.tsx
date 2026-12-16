import { useEffect, useState } from 'react'
import { AlertTriangle, Bot, BookOpen, Check } from 'lucide-react'
import {
  ztafApi,
  type IncidentDetailDto,
  type IncidentSummaryDto,
} from '../api/ztafApi'

const SEVERITIES = ['ALL', 'CRITICAL', 'HIGH', 'MEDIUM', 'LOW']

export function IncidentsTraceView() {
  const [incidents, setIncidents] = useState<IncidentSummaryDto[]>([])
  const [severityFilter, setSeverityFilter] = useState('ALL')
  const [selectedDetail, setSelectedDetail] = useState<IncidentDetailDto | null>(null)
  const [loadingDetail, setLoadingDetail] = useState(false)
  const [approvingId, setApprovingId] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ztafApi
      .listIncidents()
      .then((data) => {
        if (!active) return
        setIncidents(data)
        if (data.length > 0) {
          return ztafApi.getIncidentDetail(data[0].id).then((detail) => {
            if (active) setSelectedDetail(detail)
          })
        }
      })
      .catch((err: unknown) => {
        if (active) {
          setError(err instanceof Error ? err.message : 'Unable to load incidents')
        }
      })

    const source = new EventSource('/api/v1/telemetry/stream')
    source.addEventListener('incident-created', (event) => {
      try {
        const created = JSON.parse((event as MessageEvent).data) as IncidentSummaryDto
        setIncidents((prev) => [created, ...prev.filter((i) => i.id !== created.id)].slice(0, 50))
      } catch {
        // Ignore malformed SSE payload
      }
    })

    return () => {
      active = false
      source.close()
    }
  }, [])

  async function handleSelectIncident(id: number) {
    setLoadingDetail(true)
    setError(null)
    try {
      const detail = await ztafApi.getIncidentDetail(id)
      setSelectedDetail(detail)
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to load incident reasoning trace')
    } finally {
      setLoadingDetail(false)
    }
  }

  async function handleQuickApprove(actionId: number, findingId: number) {
    setApprovingId(actionId)
    setError(null)
    try {
      await ztafApi.approveRemediation(actionId)
      const detail = await ztafApi.getIncidentDetail(findingId)
      setSelectedDetail(detail)
      const refreshed = await ztafApi.listIncidents()
      setIncidents(refreshed)
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Remediation execution failed')
    } finally {
      setApprovingId(null)
    }
  }

  const filtered =
    severityFilter === 'ALL'
      ? incidents
      : incidents.filter((i) => i.severity === severityFilter)

  return (
    <div className="space-y-5">
      {error && (
        <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-4 text-sm text-amber-200">
          {error}
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2">
        {SEVERITIES.map((sev) => (
          <button
            key={sev}
            onClick={() => setSeverityFilter(sev)}
            className={`px-3 py-1 rounded-lg text-xs font-semibold cursor-pointer transition-colors ${
              severityFilter === sev
                ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/40'
                : 'bg-slate-900 text-slate-400 border border-slate-800 hover:text-slate-200'
            }`}
          >
            {sev}
          </button>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        {/* Findings List */}
        <div className="lg:col-span-5 rounded-xl border border-slate-800 bg-slate-900/40 overflow-hidden">
          <div className="px-4 py-3 border-b border-slate-800 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-white flex items-center gap-2">
              <AlertTriangle className="h-4 w-4 text-amber-400" />
              IAM Zero Trust Findings
            </h3>
            <span className="text-xs text-slate-400">{filtered.length} shown</span>
          </div>

          {filtered.length === 0 ? (
            <div className="p-6 text-sm text-slate-400">
              No findings yet. Trigger a scenario in the IAM Simulator tab to see the 4-stage AI reasoning trace.
            </div>
          ) : (
            <ul className="divide-y divide-slate-800">
              {filtered.map((item) => {
                const isSelected = selectedDetail?.finding.id === item.id
                return (
                  <li key={item.id}>
                    <button
                      onClick={() => handleSelectIncident(item.id)}
                      className={`w-full text-left p-4 transition-colors cursor-pointer ${
                        isSelected ? 'bg-emerald-500/10' : 'hover:bg-slate-900/70'
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span
                          className={`text-xs font-semibold px-2 py-0.5 rounded ${
                            item.severity === 'CRITICAL'
                              ? 'bg-rose-500/15 text-rose-300 border border-rose-500/30'
                              : item.severity === 'HIGH'
                                ? 'bg-amber-500/15 text-amber-300 border border-amber-500/30'
                                : 'bg-sky-500/15 text-sky-300 border border-sky-500/30'
                          }`}
                        >
                          {item.severity} · {item.riskScore}/100
                        </span>
                        <span className="text-xs font-mono text-slate-400">{item.status}</span>
                      </div>
                      <p className="text-sm font-medium text-white mt-2">{item.title}</p>
                      <p className="text-xs text-slate-400 mt-1 line-clamp-2">{item.summary}</p>
                    </button>
                  </li>
                )
              })}
            </ul>
          )}
        </div>

        {/* 4-Stage Agent Reasoning Trace */}
        <div className="lg:col-span-7 rounded-xl border border-slate-800 bg-slate-900/40 p-5 space-y-5">
          {loadingDetail ? (
            <p className="text-sm text-slate-400">Loading explainable agent reasoning trace...</p>
          ) : !selectedDetail ? (
            <p className="text-sm text-slate-400">
              Select a finding on the left to inspect its 4-stage AI reasoning steps and RAG citations.
            </p>
          ) : (
            <>
              <div className="border-b border-slate-800 pb-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h3 className="text-base font-semibold text-white">
                    {selectedDetail.finding.title}
                  </h3>
                  <span className="text-xs font-mono px-2.5 py-1 rounded bg-slate-800 text-emerald-300">
                    {selectedDetail.finding.status}
                  </span>
                </div>
                <p className="text-xs text-slate-300 mt-1.5">{selectedDetail.finding.summary}</p>
              </div>

              <div className="space-y-3">
                <h4 className="text-xs uppercase tracking-wider text-slate-400 flex items-center gap-1.5">
                  <Bot className="h-3.5 w-3.5 text-emerald-400" />
                  Multi-Agent Reasoning Timeline
                </h4>

                {selectedDetail.reasoningSteps.map((step) => (
                  <div
                    key={step.id}
                    className="rounded-lg border border-slate-800 bg-slate-950/70 p-3.5 space-y-2"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="text-xs font-semibold text-emerald-300">
                        Step {step.stepOrder}: {step.agentName}
                      </span>
                      {step.decision && (
                        <span className="text-xs font-mono px-2 py-0.5 rounded bg-slate-800 text-slate-200">
                          {step.decision}
                        </span>
                      )}
                    </div>
                    <p className="text-xs text-slate-300">{step.rationale}</p>

                    {step.citations && step.citations.length > 0 && (
                      <div className="pt-2 border-t border-slate-800/80 space-y-1.5">
                        <p className="text-xs text-slate-400 flex items-center gap-1">
                          <BookOpen className="h-3 w-3 text-emerald-400" />
                          Grounded RAG Policy Citations
                        </p>
                        <div className="grid grid-cols-1 gap-1.5">
                          {step.citations.map((c, idx) => (
                            <div
                              key={`${c.chunkId}-${idx}`}
                              className="text-xs rounded border border-slate-800 bg-slate-900/80 p-2"
                            >
                              <span className="font-semibold text-emerald-300">
                                {c.standardName}
                              </span>{' '}
                              · <span className="text-white">{c.sectionTitle}</span>
                              <p className="text-slate-400 mt-0.5 line-clamp-2">{c.snippet}</p>
                            </div>
                          ))}
                        </div>
                      </div>
                    )}
                  </div>
                ))}
              </div>

              {selectedDetail.remediations.length > 0 && (
                <div className="pt-3 border-t border-slate-800 space-y-2">
                  <h4 className="text-xs uppercase tracking-wider text-slate-400">
                    Proposed IAM Remediation Playbook
                  </h4>
                  {selectedDetail.remediations.map((rem) => (
                    <div
                      key={rem.id}
                      className="rounded-lg border border-slate-800 bg-slate-950/70 p-3 flex flex-wrap items-center justify-between gap-3"
                    >
                      <div>
                        <p className="text-xs font-mono text-white">{rem.playbookName}</p>
                        <p className="text-xs text-slate-400 font-mono mt-0.5">{rem.parameters}</p>
                      </div>
                      <div className="flex items-center gap-2">
                        <span className="text-xs px-2 py-0.5 rounded bg-slate-800 text-slate-300">
                          {rem.status}
                        </span>
                        {rem.status === 'PENDING_APPROVAL' && (
                          <button
                            onClick={() => handleQuickApprove(rem.id, selectedDetail.finding.id)}
                            disabled={approvingId === rem.id}
                            className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-xs font-semibold text-white cursor-pointer"
                          >
                            <Check className="h-3.5 w-3.5" />
                            Approve &amp; Execute
                          </button>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  )
}
