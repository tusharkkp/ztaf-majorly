import { useEffect, useState } from 'react'
import { ExternalLink, KeyRound, Check, X, Copy, ShieldAlert } from 'lucide-react'
import {
  ztafApi,
  type FederatedSessionDto,
  type FederatedSessionIssueResponse,
} from '../api/ztafApi'

export function FederationView() {
  const [sessions, setSessions] = useState<FederatedSessionDto[]>([])
  const [requester, setRequester] = useState('dev-alice')
  const [roleArn, setRoleArn] = useState('arn:aws:iam::123456789012:role/ztaf-demo-readonly-role')
  const [durationSeconds, setDurationSeconds] = useState(900)
  const [scopePreset, setScopePreset] = useState('IAM_READ_ONLY')
  const [justification, setJustification] = useState(
    'Investigating IAM policy attachment drift on sandbox user'
  )
  const [submitting, setSubmitting] = useState(false)
  const [busyId, setBusyId] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [issued, setIssued] = useState<FederatedSessionIssueResponse | null>(null)
  const [copied, setCopied] = useState(false)

  useEffect(() => {
    let active = true
    ztafApi
      .listFederatedSessions()
      .then((data) => {
        if (active) setSessions(data)
      })
      .catch((err: unknown) => {
        if (active) {
          setError(err instanceof Error ? err.message : 'Unable to load federated sessions')
        }
      })
    return () => {
      active = false
    }
  }, [])

  async function handleRequest(e: React.FormEvent) {
    e.preventDefault()
    setSubmitting(true)
    setError(null)
    try {
      const created = await ztafApi.requestFederatedAccess({
        requester,
        roleArn,
        durationSeconds,
        scopePreset,
        justification,
      })
      setSessions((prev) => [created, ...prev])
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to submit JIT request')
    } finally {
      setSubmitting(false)
    }
  }

  async function handleApprove(id: number) {
    setBusyId(id)
    setError(null)
    setCopied(false)
    try {
      const res = await ztafApi.approveFederatedSession(id)
      setIssued(res)
      setSessions((prev) => prev.map((s) => (s.id === id ? res.session : s)))
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Approval / STS AssumeRole failed')
    } finally {
      setBusyId(null)
    }
  }

  async function handleReject(id: number) {
    setBusyId(id)
    setError(null)
    try {
      const updated = await ztafApi.rejectFederatedSession(id)
      setSessions((prev) => prev.map((s) => (s.id === id ? updated : s)))
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Rejection failed')
    } finally {
      setBusyId(null)
    }
  }

  async function handleCopyUrl() {
    if (!issued) return
    await navigator.clipboard.writeText(issued.federatedUrl)
    setCopied(true)
  }

  return (
    <div className="space-y-6">
      {issued && (
        <div className="rounded-xl border border-emerald-500/40 bg-emerald-500/10 p-5 space-y-3">
          <div className="flex items-center justify-between gap-4">
            <div>
              <h3 className="text-sm font-semibold text-emerald-300">
                Federated AWS Console URL Issued (Session #{issued.session.id})
              </h3>
              <p className="text-xs text-slate-300 mt-0.5">
                Expires at{' '}
                {issued.session.expiresAt
                  ? new Date(issued.session.expiresAt).toLocaleString()
                  : 'shortly'}{' '}
                · Scoped inline STS policy applied · Held in memory only
              </p>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                onClick={handleCopyUrl}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-emerald-500/40 bg-slate-900/80 text-xs font-medium text-emerald-200 hover:bg-slate-900 cursor-pointer"
              >
                <Copy className="h-3.5 w-3.5" />
                {copied ? 'Copied' : 'Copy URL'}
              </button>
              <a
                href={issued.federatedUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-xs font-semibold text-white"
              >
                Launch Federated AWS Console
                <ExternalLink className="h-3.5 w-3.5" />
              </a>
            </div>
          </div>
          <div className="text-xs font-mono bg-slate-950/70 border border-slate-800 rounded p-2.5 text-slate-300 break-all">
            {issued.federatedUrl}
          </div>
        </div>
      )}

      {error && (
        <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-4 text-sm text-amber-200 flex items-center gap-2">
          <ShieldAlert className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* JIT Request Form */}
      <form
        onSubmit={handleRequest}
        className="rounded-xl border border-slate-800 bg-slate-900/50 p-5 space-y-4"
      >
        <div className="flex items-center justify-between">
          <h3 className="text-sm font-semibold text-white flex items-center gap-2">
            <KeyRound className="h-4 w-4 text-emerald-400" />
            Request Just-In-Time Federated AWS Console Access
          </h3>
          <span className="text-xs text-slate-400">Default guardrail: HITL_APPROVAL</span>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div>
            <label className="block text-xs text-slate-400 mb-1">Requester Identity</label>
            <input
              value={requester}
              onChange={(e) => setRequester(e.target.value)}
              required
              className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white"
            />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">
              Target IAM Role ARN (must start with ztaf-demo-)
            </label>
            <input
              value={roleArn}
              onChange={(e) => setRoleArn(e.target.value)}
              required
              className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white font-mono"
            />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Least-Privilege Session Scope</label>
            <select
              value={scopePreset}
              onChange={(e) => setScopePreset(e.target.value)}
              className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white"
            >
              <option value="IAM_READ_ONLY">IAM_READ_ONLY (iam:Get*, iam:List*)</option>
              <option value="SECURITY_AUDIT">SECURITY_AUDIT (+ cloudtrail:LookupEvents)</option>
            </select>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Session Duration</label>
            <select
              value={durationSeconds}
              onChange={(e) => setDurationSeconds(Number(e.target.value))}
              className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white"
            >
              <option value={900}>15 minutes (900s)</option>
              <option value={1800}>30 minutes (1800s)</option>
              <option value={3600}>60 minutes (3600s)</option>
            </select>
          </div>
        </div>

        <div>
          <label className="block text-xs text-slate-400 mb-1">Business Justification</label>
          <input
            value={justification}
            onChange={(e) => setJustification(e.target.value)}
            required
            className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white"
          />
        </div>

        <div className="flex justify-end">
          <button
            type="submit"
            disabled={submitting}
            className="px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-xs font-semibold text-white cursor-pointer"
          >
            {submitting ? 'Submitting...' : 'Submit JIT Access Request'}
          </button>
        </div>
      </form>

      {/* Sessions List */}
      <div className="rounded-xl border border-slate-800 bg-slate-900/40 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
          <h3 className="text-sm font-semibold text-white">Federated Access Requests &amp; Sessions</h3>
          <span className="text-xs text-slate-400">{sessions.length} total</span>
        </div>

        {sessions.length === 0 ? (
          <div className="p-6 text-sm text-slate-400">
            No JIT federated sessions yet. Submit a request above to start the HITL approval flow.
          </div>
        ) : (
          <ul className="divide-y divide-slate-800">
            {sessions.map((s) => (
              <li key={s.id} className="p-4 flex flex-col md:flex-row md:items-center justify-between gap-4">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="text-xs font-mono text-slate-400">#{s.id}</span>
                    <span className="text-sm font-semibold text-white">{s.requester}</span>
                    <span
                      className={`text-xs px-2 py-0.5 rounded font-medium ${
                        s.status === 'ACTIVE'
                          ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                          : s.status === 'PENDING_APPROVAL'
                            ? 'bg-amber-500/15 text-amber-300 border border-amber-500/30'
                            : 'bg-rose-500/15 text-rose-300 border border-rose-500/30'
                      }`}
                    >
                      {s.status}
                    </span>
                    <span className="text-xs text-slate-400">Risk {s.riskScore}/100</span>
                    <span className="text-xs text-slate-500">{Math.round(s.durationSec / 60)}m</span>
                  </div>
                  <p className="text-xs font-mono text-slate-400">{s.roleArn}</p>
                  <p className="text-xs text-slate-300">{s.rationale}</p>
                </div>

                {s.status === 'PENDING_APPROVAL' && (
                  <div className="flex items-center gap-2 shrink-0">
                    <button
                      onClick={() => handleApprove(s.id)}
                      disabled={busyId === s.id}
                      className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-xs font-semibold text-white cursor-pointer"
                    >
                      <Check className="h-3.5 w-3.5" />
                      Approve &amp; Issue URL
                    </button>
                    <button
                      onClick={() => handleReject(s.id)}
                      disabled={busyId === s.id}
                      className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-rose-500/40 bg-rose-500/10 hover:bg-rose-500/20 disabled:opacity-50 text-xs font-semibold text-rose-300 cursor-pointer"
                    >
                      <X className="h-3.5 w-3.5" />
                      Reject
                    </button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}
