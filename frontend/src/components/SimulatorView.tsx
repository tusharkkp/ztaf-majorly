import { useEffect, useState } from 'react'
import { PlayCircle, Radio } from 'lucide-react'
import { ztafApi, type SecurityEventDto } from '../api/ztafApi'

const SCENARIOS = [
  {
    id: 'ATTACH_ADMIN_POLICY',
    label: 'Attach AdministratorAccess',
    description: 'Simulates CloudTrail AttachUserPolicy attaching AdministratorAccess to target user',
  },
  {
    id: 'INLINE_WILDCARD_POLICY',
    label: 'Put Wildcard Inline Policy (*:*)',
    description: 'Simulates PutUserPolicy granting Action:* Resource:* inline privilege escalation',
  },
  {
    id: 'CREATE_ACCESS_KEY',
    label: 'Create Long-Lived Access Key',
    description: 'Simulates IAM CreateAccessKey creating standing credentials instead of STS federation',
  },
  {
    id: 'ANOMALOUS_ASSUME_ROLE',
    label: 'Anomalous STS AssumeRole',
    description: 'Simulates off-hours AssumeRole from an untrusted IP address',
  },
]

export function SimulatorView() {
  const [events, setEvents] = useState<SecurityEventDto[]>([])
  const [targetUser, setTargetUser] = useState('ztaf-demo-user')
  const [sourceIp, setSourceIp] = useState('198.51.100.42')
  const [sseConnected, setSseConnected] = useState(false)
  const [busyScenario, setBusyScenario] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    ztafApi
      .listTelemetryEvents()
      .then(setEvents)
      .catch((err: unknown) => {
        setError(err instanceof Error ? err.message : 'Unable to fetch telemetry events')
      })

    const source = new EventSource('/api/v1/telemetry/stream')
    source.onopen = () => setSseConnected(true)
    source.onerror = () => setSseConnected(false)
    source.addEventListener('telemetry-event', (event) => {
      try {
        const parsed = JSON.parse((event as MessageEvent).data) as SecurityEventDto
        setEvents((prev) => [parsed, ...prev.filter((e) => e.id !== parsed.id)].slice(0, 50))
      } catch {
        // Ignore malformed SSE payload
      }
    })

    return () => {
      source.close()
    }
  }, [])

  async function handleSimulate(scenario: string) {
    setBusyScenario(scenario)
    setError(null)
    try {
      const created = await ztafApi.simulateTelemetry({
        scenario,
        targetUser,
        sourceIp,
      })
      setEvents((prev) => [created, ...prev.filter((e) => e.id !== created.id)].slice(0, 50))
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Simulation failed')
    } finally {
      setBusyScenario(null)
    }
  }

  return (
    <div className="space-y-6">
      {error && (
        <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-4 text-sm text-amber-200">
          {error}
        </div>
      )}

      <div className="rounded-xl border border-slate-800 bg-slate-900/50 p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <h3 className="text-sm font-semibold text-white">IAM Attack &amp; Drift Simulator</h3>
            <p className="text-xs text-slate-400 mt-0.5">
              Injects EventBridge-formatted CloudTrail IAM/STS events into PostgreSQL and the live SSE feed
            </p>
          </div>
          <span
            className={`inline-flex items-center gap-1.5 text-xs px-2.5 py-1 rounded-full ${
              sseConnected
                ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                : 'bg-slate-800 text-slate-400'
            }`}
          >
            <Radio className="h-3.5 w-3.5" />
            {sseConnected ? 'SSE Stream Live' : 'SSE Connecting...'}
          </span>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div>
            <label className="block text-xs text-slate-400 mb-1">Target IAM User</label>
            <input
              value={targetUser}
              onChange={(e) => setTargetUser(e.target.value)}
              className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white font-mono"
            />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Simulated Source IP</label>
            <input
              value={sourceIp}
              onChange={(e) => setSourceIp(e.target.value)}
              className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white font-mono"
            />
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
          {SCENARIOS.map((s) => (
            <button
              key={s.id}
              onClick={() => handleSimulate(s.id)}
              disabled={busyScenario === s.id}
              className="text-left rounded-lg border border-slate-800 bg-slate-950/70 hover:border-emerald-500/40 hover:bg-slate-900 p-3.5 transition-colors cursor-pointer disabled:opacity-50"
            >
              <div className="flex items-center justify-between">
                <span className="text-sm font-medium text-white">{s.label}</span>
                <PlayCircle className="h-4 w-4 text-emerald-400 shrink-0" />
              </div>
              <p className="text-xs text-slate-400 mt-1">{s.description}</p>
            </button>
          ))}
        </div>
      </div>

      {/* Live Telemetry Feed */}
      <div className="rounded-xl border border-slate-800 bg-slate-900/40 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
          <h3 className="text-sm font-semibold text-white">Live IAM &amp; STS Telemetry Feed</h3>
          <span className="text-xs text-slate-400">{events.length} events</span>
        </div>

        {events.length === 0 ? (
          <div className="p-6 text-sm text-slate-400">
            No telemetry events recorded yet. Trigger a simulation above or send IAM activity via AWS SQS.
          </div>
        ) : (
          <ul className="divide-y divide-slate-800">
            {events.map((ev) => (
              <li key={ev.id} className="p-4 flex flex-col md:flex-row md:items-center justify-between gap-2">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="text-xs px-2 py-0.5 rounded bg-sky-500/15 text-sky-300 border border-sky-500/30 font-mono">
                      {ev.eventName}
                    </span>
                    <span className="text-xs text-slate-400">{ev.eventSource}</span>
                    {ev.sourceIp && <span className="text-xs font-mono text-slate-500">{ev.sourceIp}</span>}
                  </div>
                  <p className="text-xs text-slate-300 font-mono mt-1">
                    Actor: {ev.actorArn ?? 'unknown'} → Target: {ev.targetArn ?? 'n/a'}
                  </p>
                </div>
                <span className="text-xs text-slate-500 shrink-0">
                  {new Date(ev.receivedAt).toLocaleString()}
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}
