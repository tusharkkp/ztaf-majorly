import { useEffect, useState } from 'react'
import {
  ShieldCheck,
  KeyRound,
  AlertTriangle,
  CheckCircle2,
  BookOpen,
  PlayCircle,
  Activity,
  RefreshCw,
  ArrowRight,
} from 'lucide-react'
import {
  ztafApi,
  type DashboardSummaryDto,
  type HealthStatus,
  type IamPostureSnapshot,
} from './api/ztafApi'
import { FederationView } from './components/FederationView'
import { IncidentsTraceView } from './components/IncidentsTraceView'
import { KnowledgeBaseView } from './components/KnowledgeBaseView'
import { RemediationsView } from './components/RemediationsView'
import { SimulatorView } from './components/SimulatorView'

type NavTab =
  | 'overview'
  | 'federation'
  | 'incidents'
  | 'remediations'
  | 'knowledge'
  | 'simulator'

const NAV_ITEMS: { id: NavTab; label: string; icon: typeof ShieldCheck }[] = [
  { id: 'overview', label: 'IAM Overview', icon: ShieldCheck },
  { id: 'federation', label: 'JIT Federated URL', icon: KeyRound },
  { id: 'incidents', label: 'Incidents & AI Trace', icon: AlertTriangle },
  { id: 'remediations', label: 'HITL Remediations', icon: CheckCircle2 },
  { id: 'knowledge', label: 'RAG Knowledge Base', icon: BookOpen },
  { id: 'simulator', label: 'IAM Simulator', icon: PlayCircle },
]

export function App() {
  const [activeTab, setActiveTab] = useState<NavTab>('overview')
  const [health, setHealth] = useState<HealthStatus | null>(null)
  const [healthError, setHealthError] = useState<string | null>(null)
  const [summary, setSummary] = useState<DashboardSummaryDto | null>(null)
  const [posture, setPosture] = useState<IamPostureSnapshot | null>(null)
  const [postureError, setPostureError] = useState<string | null>(null)
  const [scanning, setScanning] = useState(false)

  useEffect(() => {
    let active = true
    ztafApi
      .getHealth()
      .then((data) => {
        if (active) {
          setHealth(data)
          setHealthError(null)
        }
      })
      .catch((err: unknown) => {
        if (active) {
          setHealthError(err instanceof Error ? err.message : 'Backend offline')
        }
      })

    ztafApi
      .getDashboardSummary()
      .then((data) => {
        if (active) setSummary(data)
      })
      .catch(() => {
        // Summary stays null if DB/backend is offline
      })

    return () => {
      active = false
    }
  }, [activeTab])

  async function handleScanIam() {
    setScanning(true)
    setPostureError(null)
    try {
      const data = await ztafApi.scanIamPosture()
      setPosture(data)
    } catch (err: unknown) {
      setPostureError(err instanceof Error ? err.message : 'Failed to scan AWS IAM')
    } finally {
      setScanning(false)
    }
  }

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex">
      {/* Sidebar */}
      <aside className="w-64 border-r border-slate-800 bg-slate-900/60 p-5 flex flex-col justify-between">
        <div>
          <div className="flex items-center gap-2.5 mb-8">
            <div className="h-9 w-9 rounded-lg bg-emerald-500/15 border border-emerald-500/40 flex items-center justify-center">
              <ShieldCheck className="h-5 w-5 text-emerald-400" />
            </div>
            <div>
              <h1 className="text-sm font-semibold tracking-wide text-white">ZTAF Command</h1>
              <p className="text-xs text-slate-400">AWS IAM Zero Trust</p>
            </div>
          </div>

          <nav className="space-y-1.5">
            {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
              const active = activeTab === id
              return (
                <button
                  key={id}
                  onClick={() => setActiveTab(id)}
                  className={`w-full flex items-center justify-between px-3 py-2.5 rounded-lg text-sm font-medium transition-colors cursor-pointer ${
                    active
                      ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                      : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/60'
                  }`}
                >
                  <span className="flex items-center gap-3">
                    <Icon className="h-4 w-4 shrink-0" />
                    <span>{label}</span>
                  </span>
                  {id === 'remediations' && summary && summary.pendingRemediations > 0 && (
                    <span className="text-xs px-1.5 py-0.5 rounded bg-amber-500/20 text-amber-300 font-mono">
                      {summary.pendingRemediations}
                    </span>
                  )}
                  {id === 'federation' && summary && summary.pendingFederatedSessions > 0 && (
                    <span className="text-xs px-1.5 py-0.5 rounded bg-amber-500/20 text-amber-300 font-mono">
                      {summary.pendingFederatedSessions}
                    </span>
                  )}
                </button>
              )
            })}
          </nav>
        </div>

        <div className="rounded-lg border border-slate-800 bg-slate-950/70 p-3 text-xs space-y-1.5">
          <div className="flex items-center justify-between">
            <span className="text-slate-400 flex items-center gap-1.5">
              <Activity className="h-3.5 w-3.5" /> Backend
            </span>
            {health ? (
              <span className="px-2 py-0.5 rounded-full bg-emerald-500/15 text-emerald-300 font-medium">
                {health.status}
              </span>
            ) : (
              <span className="px-2 py-0.5 rounded-full bg-amber-500/15 text-amber-300 font-medium">
                Offline
              </span>
            )}
          </div>
          <div className="text-slate-500 truncate">
            {health
              ? `Mode: ${summary?.guardrailMode ?? health.defaultGuardrailMode}`
              : healthError ?? 'Checking /api/v1/health...'}
          </div>
        </div>
      </aside>

      {/* Main Content */}
      <main className="flex-1 p-8">
        <header className="mb-8 flex items-center justify-between border-b border-slate-800 pb-5">
          <div>
            <h2 className="text-2xl font-semibold text-white">
              {NAV_ITEMS.find((n) => n.id === activeTab)?.label}
            </h2>
            <p className="text-sm text-slate-400 mt-1">
              Agentic AI Zero Trust Architecture for AWS IAM &amp; Just-In-Time Federated Access
            </p>
          </div>
          <div className="flex items-center gap-3">
            {activeTab === 'overview' && (
              <button
                onClick={handleScanIam}
                disabled={scanning}
                className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-xs font-semibold text-white cursor-pointer transition-colors"
              >
                <RefreshCw className={`h-3.5 w-3.5 ${scanning ? 'animate-spin' : ''}`} />
                {scanning ? 'Scanning IAM...' : 'Scan Live AWS IAM'}
              </button>
            )}
            <div className="text-xs px-3 py-1.5 rounded-md border border-slate-700 bg-slate-900 text-slate-300">
              Guardrail:{' '}
              <span className="text-emerald-400 font-semibold">
                {summary?.guardrailMode ?? health?.defaultGuardrailMode ?? 'HITL_APPROVAL'}
              </span>
            </div>
          </div>
        </header>

        {activeTab === 'federation' && <FederationView />}
        {activeTab === 'incidents' && <IncidentsTraceView />}
        {activeTab === 'remediations' && <RemediationsView />}
        {activeTab === 'knowledge' && <KnowledgeBaseView />}
        {activeTab === 'simulator' && <SimulatorView />}

        {activeTab === 'overview' && (
          <div className="space-y-6">
            <section className="grid grid-cols-1 md:grid-cols-4 gap-4">
              <div className="rounded-xl border border-slate-800 bg-slate-900/50 p-5">
                <p className="text-xs uppercase tracking-wider text-slate-400">IAM Trust Score</p>
                <p className="text-2xl font-bold text-white mt-2">
                  {posture ? `${posture.trustScore} / 100` : '--'}
                </p>
                <p className="text-xs text-slate-400 mt-1">
                  {posture
                    ? `${posture.totalUsers} Users · ${posture.totalRoles} Roles`
                    : 'Run live AWS IAM scan'}
                </p>
              </div>
              <div className="rounded-xl border border-slate-800 bg-slate-900/50 p-5">
                <p className="text-xs uppercase tracking-wider text-slate-400">Open AI Findings</p>
                <p className="text-2xl font-bold text-white mt-2">
                  {summary ? summary.openIncidents : '--'}
                </p>
                <p className="text-xs text-slate-400 mt-1">
                  {summary
                    ? `${summary.criticalIncidents} CRITICAL · ${summary.totalEvents} telemetry events`
                    : 'Waiting for backend'}
                </p>
              </div>
              <div className="rounded-xl border border-slate-800 bg-slate-900/50 p-5">
                <p className="text-xs uppercase tracking-wider text-slate-400">HITL Queue</p>
                <p className="text-2xl font-bold text-white mt-2">
                  {summary ? summary.pendingRemediations : '--'}
                </p>
                <p className="text-xs text-slate-400 mt-1">
                  {summary
                    ? `${summary.executedRemediations} remediations executed`
                    : 'Waiting for backend'}
                </p>
              </div>
              <div className="rounded-xl border border-slate-800 bg-slate-900/50 p-5">
                <p className="text-xs uppercase tracking-wider text-slate-400">
                  JIT Federated Sessions
                </p>
                <p className="text-2xl font-bold text-white mt-2">
                  {summary ? summary.activeFederatedSessions : '--'}
                </p>
                <p className="text-xs text-slate-400 mt-1">
                  {summary
                    ? `${summary.pendingFederatedSessions} pending · ${summary.indexedKnowledgeChunks} RAG chunks`
                    : 'Waiting for backend'}
                </p>
              </div>
            </section>

            {/* Quick Workflow Actions */}
            <section className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <button
                onClick={() => setActiveTab('federation')}
                className="text-left rounded-xl border border-slate-800 bg-slate-900/40 hover:border-emerald-500/40 p-5 transition-colors cursor-pointer"
              >
                <div className="flex items-center justify-between">
                  <span className="text-sm font-semibold text-white">Issue Federated AWS URL</span>
                  <ArrowRight className="h-4 w-4 text-emerald-400" />
                </div>
                <p className="text-xs text-slate-400 mt-1">
                  Request Just-In-Time STS AssumeRole console access under HITL approval.
                </p>
              </button>
              <button
                onClick={() => setActiveTab('simulator')}
                className="text-left rounded-xl border border-slate-800 bg-slate-900/40 hover:border-emerald-500/40 p-5 transition-colors cursor-pointer"
              >
                <div className="flex items-center justify-between">
                  <span className="text-sm font-semibold text-white">Simulate IAM Escalation</span>
                  <ArrowRight className="h-4 w-4 text-emerald-400" />
                </div>
                <p className="text-xs text-slate-400 mt-1">
                  Trigger CloudTrail IAM scenarios and inspect live 4-agent RAG reasoning.
                </p>
              </button>
              <button
                onClick={() => setActiveTab('knowledge')}
                className="text-left rounded-xl border border-slate-800 bg-slate-900/40 hover:border-emerald-500/40 p-5 transition-colors cursor-pointer"
              >
                <div className="flex items-center justify-between">
                  <span className="text-sm font-semibold text-white">Sync RAG Knowledge Base</span>
                  <ArrowRight className="h-4 w-4 text-emerald-400" />
                </div>
                <p className="text-xs text-slate-400 mt-1">
                  Index NIST SP 800-207, AWS IAM Best Practices, and Org Policies into pgvector.
                </p>
              </button>
            </section>

            {postureError && (
              <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-4 text-sm text-amber-200">
                <span className="font-semibold">IAM Scan Notice:</span> {postureError}
              </div>
            )}

            {posture && (
              <div className="rounded-xl border border-slate-800 bg-slate-900/40 overflow-hidden">
                <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-white">Live AWS IAM Posture Findings</h3>
                  <span className="text-xs text-slate-400">
                    Scanned at {new Date(posture.scannedAt).toLocaleString()}
                  </span>
                </div>
                {posture.findings.length === 0 ? (
                  <div className="p-6 text-sm text-emerald-300">
                    No IAM Zero Trust violations detected in this scan.
                  </div>
                ) : (
                  <ul className="divide-y divide-slate-800">
                    {posture.findings.map((finding, idx) => (
                      <li
                        key={`${finding.resourceName}-${idx}`}
                        className="p-4 flex items-start justify-between gap-4"
                      >
                        <div>
                          <div className="flex items-center gap-2">
                            <span className="text-xs font-semibold px-2 py-0.5 rounded bg-rose-500/15 text-rose-300 border border-rose-500/30">
                              {finding.severity}
                            </span>
                            <span className="text-sm font-medium text-white">{finding.title}</span>
                          </div>
                          <p className="text-xs text-slate-400 mt-1">{finding.description}</p>
                          <p className="text-xs text-slate-500 mt-1 font-mono">
                            {finding.resourceArn}
                          </p>
                        </div>
                        <span className="text-xs px-2.5 py-1 rounded bg-slate-800 text-slate-300 font-mono shrink-0">
                          {finding.recommendedPlaybook}
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            )}
          </div>
        )}
      </main>
    </div>
  )
}

export default App
