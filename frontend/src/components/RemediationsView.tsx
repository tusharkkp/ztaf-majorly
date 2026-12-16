import { useEffect, useState } from 'react'
import { Check, CheckCircle2, Shield, X } from 'lucide-react'
import {
  ztafApi,
  type GuardrailPolicyDto,
  type RemediationActionDto,
} from '../api/ztafApi'

const MODES: { id: GuardrailPolicyDto['mode']; label: string; desc: string }[] = [
  {
    id: 'HITL_APPROVAL',
    label: 'HITL_APPROVAL (Default)',
    desc: 'Pause IAM mutations in PENDING_APPROVAL until approved by a human reviewer.',
  },
  {
    id: 'AUTO_REMEDIATE',
    label: 'AUTO_REMEDIATE',
    desc: 'Automatically execute allow-listed playbooks on ztaf-demo-* targets within risk cap.',
  },
  {
    id: 'OBSERVE_ONLY',
    label: 'OBSERVE_ONLY',
    desc: 'Log explainable findings and recommendations without modifying AWS IAM.',
  },
]

export function RemediationsView() {
  const [policy, setPolicy] = useState<GuardrailPolicyDto | null>(null)
  const [actions, setActions] = useState<RemediationActionDto[]>([])
  const [busyId, setBusyId] = useState<number | null>(null)
  const [updatingMode, setUpdatingMode] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    Promise.all([ztafApi.getGuardrailPolicy(), ztafApi.listRemediations()])
      .then(([pol, acts]) => {
        if (!active) return
        setPolicy(pol)
        setActions(acts)
      })
      .catch((err: unknown) => {
        if (active) {
          setError(err instanceof Error ? err.message : 'Unable to load remediations')
        }
      })
    return () => {
      active = false
    }
  }, [])

  async function handleModeChange(mode: GuardrailPolicyDto['mode']) {
    setUpdatingMode(true)
    setError(null)
    try {
      const updated = await ztafApi.updateGuardrailPolicy({
        mode,
        autoRemediateMaxRisk: policy?.autoRemediateMaxRisk ?? 75,
      })
      setPolicy(updated)
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to update guardrail mode')
    } finally {
      setUpdatingMode(false)
    }
  }

  async function handleApprove(id: number) {
    setBusyId(id)
    setError(null)
    try {
      const updated = await ztafApi.approveRemediation(id)
      setActions((prev) => prev.map((a) => (a.id === id ? updated : a)))
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Approve failed')
    } finally {
      setBusyId(null)
    }
  }

  async function handleReject(id: number) {
    setBusyId(id)
    setError(null)
    try {
      const updated = await ztafApi.rejectRemediation(id)
      setActions((prev) => prev.map((a) => (a.id === id ? updated : a)))
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Reject failed')
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div className="space-y-6">
      {error && (
        <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-4 text-sm text-amber-200">
          {error}
        </div>
      )}

      {/* Guardrail Policy Selector */}
      <div className="rounded-xl border border-slate-800 bg-slate-900/50 p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="text-sm font-semibold text-white flex items-center gap-2">
            <Shield className="h-4 w-4 text-emerald-400" />
            Zero Trust Remediation Guardrail Mode
          </h3>
          {policy && (
            <span className="text-xs text-slate-400">
              Auto-remediate max risk cap: <span className="font-mono text-white">{policy.autoRemediateMaxRisk}</span> · Target prefix:{' '}
              <span className="font-mono text-emerald-300">ztaf-demo-*</span>
            </span>
          )}
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          {MODES.map((m) => {
            const active = policy?.mode === m.id
            return (
              <button
                key={m.id}
                onClick={() => handleModeChange(m.id)}
                disabled={updatingMode}
                className={`text-left rounded-lg border p-3.5 transition-colors cursor-pointer disabled:opacity-50 ${
                  active
                    ? 'border-emerald-500/50 bg-emerald-500/10'
                    : 'border-slate-800 bg-slate-950/70 hover:border-slate-700'
                }`}
              >
                <p className={`text-xs font-semibold ${active ? 'text-emerald-300' : 'text-white'}`}>
                  {m.label}
                </p>
                <p className="text-xs text-slate-400 mt-1">{m.desc}</p>
              </button>
            )
          })}
        </div>
      </div>

      {/* Remediation Queue & Audit Log */}
      <div className="rounded-xl border border-slate-800 bg-slate-900/40 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
          <h3 className="text-sm font-semibold text-white flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 text-emerald-400" />
            IAM Remediation Queue &amp; Audit Trail
          </h3>
          <span className="text-xs text-slate-400">{actions.length} actions</span>
        </div>

        {actions.length === 0 ? (
          <div className="p-6 text-sm text-slate-400">
            No remediation actions queued yet. Simulate an IAM escalation event in the IAM Simulator tab.
          </div>
        ) : (
          <ul className="divide-y divide-slate-800">
            {actions.map((action) => (
              <li key={action.id} className="p-4 space-y-3">
                <div className="flex flex-col md:flex-row md:items-center justify-between gap-3">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-xs font-mono text-slate-400">#{action.id}</span>
                      <span className="text-sm font-semibold font-mono text-white">
                        {action.playbookName}
                      </span>
                      <span
                        className={`text-xs px-2 py-0.5 rounded font-medium ${
                          action.status === 'EXECUTED'
                            ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                            : action.status === 'PENDING_APPROVAL'
                              ? 'bg-amber-500/15 text-amber-300 border border-amber-500/30'
                              : action.status === 'FAILED' || action.status === 'REJECTED'
                                ? 'bg-rose-500/15 text-rose-300 border border-rose-500/30'
                                : 'bg-slate-800 text-slate-300'
                        }`}
                      >
                        {action.status}
                      </span>
                      <span className="text-xs text-slate-500">Mode: {action.guardrailMode}</span>
                    </div>
                    <p className="text-xs font-mono text-slate-400 mt-1">{action.parameters}</p>
                  </div>

                  {(action.status === 'PENDING_APPROVAL' || action.status === 'OBSERVED_ONLY') && (
                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        onClick={() => handleApprove(action.id)}
                        disabled={busyId === action.id}
                        className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-xs font-semibold text-white cursor-pointer"
                      >
                        <Check className="h-3.5 w-3.5" />
                        Approve &amp; Execute
                      </button>
                      <button
                        onClick={() => handleReject(action.id)}
                        disabled={busyId === action.id}
                        className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-rose-500/40 bg-rose-500/10 hover:bg-rose-500/20 disabled:opacity-50 text-xs font-semibold text-rose-300 cursor-pointer"
                      >
                        <X className="h-3.5 w-3.5" />
                        Reject
                      </button>
                    </div>
                  )}
                </div>

                {(action.beforeState || action.afterState) && (
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs font-mono">
                    <div className="rounded border border-slate-800 bg-slate-950/70 p-2.5 text-slate-400 break-all">
                      <span className="text-slate-500 block mb-1">Before State:</span>
                      {action.beforeState ?? '—'}
                    </div>
                    <div className="rounded border border-slate-800 bg-slate-950/70 p-2.5 text-slate-300 break-all">
                      <span className="text-slate-500 block mb-1">After State:</span>
                      {action.afterState ?? '—'}
                    </div>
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
