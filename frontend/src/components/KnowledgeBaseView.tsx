import { useEffect, useState } from 'react'
import { BookOpen, FileText, RefreshCw, Search, Upload } from 'lucide-react'
import {
  ztafApi,
  type IngestionReport,
  type KnowledgeChunkSummary,
  type RagQueryResponse,
} from '../api/ztafApi'

export function KnowledgeBaseView() {
  const [chunks, setChunks] = useState<KnowledgeChunkSummary[]>([])
  const [syncReport, setSyncReport] = useState<IngestionReport | null>(null)
  const [syncing, setSyncing] = useState(false)
  const [query, setQuery] = useState(
    'Why does attaching AdministratorAccess violate NIST SP 800-207 Zero Trust?'
  )
  const [synthesizeAnswer, setSynthesizeAnswer] = useState(true)
  const [queryResult, setQueryResult] = useState<RagQueryResponse | null>(null)
  const [querying, setQuerying] = useState(false)
  const [sourceName, setSourceName] = useState('org-custom-iam-rule.md')
  const [standardName, setStandardName] = useState('Organizational Policy')
  const [markdownContent, setMarkdownContent] = useState(
    '## ORG-IAM-06: Contractor JIT Sessions\nAll external contractor sessions must use ReadOnly scoped roles with max duration 1800 seconds.'
  )
  const [uploading, setUploading] = useState(false)
  const [pdfFile, setPdfFile] = useState<File | null>(null)
  const [pdfStandardName, setPdfStandardName] = useState('NIST SP 800-207')
  const [uploadingPdf, setUploadingPdf] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ztafApi
      .listKnowledgeChunks()
      .then((data) => {
        if (active) setChunks(data)
      })
      .catch((err: unknown) => {
        if (active) {
          setError(err instanceof Error ? err.message : 'Unable to load knowledge chunks')
        }
      })
    return () => {
      active = false
    }
  }, [])

  async function refreshChunks() {
    const data = await ztafApi.listKnowledgeChunks()
    setChunks(data)
  }

  async function handleSyncDirectory() {
    setSyncing(true)
    setError(null)
    try {
      const report = await ztafApi.ingestKnowledgeDirectory()
      setSyncReport(report)
      await refreshChunks()
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Knowledge ingestion failed')
    } finally {
      setSyncing(false)
    }
  }

  async function handleQuery(e: React.FormEvent) {
    e.preventDefault()
    setQuerying(true)
    setError(null)
    try {
      const res = await ztafApi.queryKnowledgeBase({
        query,
        topK: 4,
        synthesizeAnswer,
      })
      setQueryResult(res)
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'RAG query failed')
    } finally {
      setQuerying(false)
    }
  }

  async function handleUploadPolicy(e: React.FormEvent) {
    e.preventDefault()
    setUploading(true)
    setError(null)
    try {
      const report = await ztafApi.uploadKnowledgePolicy({
        sourceName,
        standardName,
        markdownContent,
      })
      setSyncReport(report)
      await refreshChunks()
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Policy upload failed')
    } finally {
      setUploading(false)
    }
  }

  async function handleUploadPdf(e: React.FormEvent) {
    e.preventDefault()
    if (!pdfFile) return
    setUploadingPdf(true)
    setError(null)
    try {
      const report = await ztafApi.uploadKnowledgePdf(pdfFile, pdfStandardName)
      setSyncReport(report)
      setPdfFile(null)
      await refreshChunks()
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'PDF upload failed')
    } finally {
      setUploadingPdf(false)
    }
  }

  return (
    <div className="space-y-6">
      {error && (
        <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-4 text-sm text-amber-200">
          {error}
        </div>
      )}

      {syncReport && (
        <div className="rounded-xl border border-emerald-500/40 bg-emerald-500/10 p-4 text-xs text-emerald-200 flex flex-wrap items-center justify-between gap-2">
          <span>{syncReport.message}</span>
          <span className="font-mono">
            Files: {syncReport.filesProcessed} · Chunks: {syncReport.chunksProcessed} · Embedded:{' '}
            {syncReport.chunksEmbedded}
          </span>
        </div>
      )}

      {/* RAG Query Tester */}
      <form
        onSubmit={handleQuery}
        className="rounded-xl border border-slate-800 bg-slate-900/50 p-5 space-y-4"
      >
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="text-sm font-semibold text-white flex items-center gap-2">
              <Search className="h-4 w-4 text-emerald-400" />
              RAG Policy Retrieval &amp; Gemini Explainability Tester
            </h3>
            <p className="text-xs text-slate-400 mt-0.5">
              Queries OpenRouter + pgvector cosine similarity across NIST SP 800-207, AWS IAM, and Org Policies
            </p>
          </div>
          <button
            type="button"
            onClick={handleSyncDirectory}
            disabled={syncing}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-medium text-white cursor-pointer disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${syncing ? 'animate-spin' : ''}`} />
            {syncing ? 'Indexing...' : 'Sync knowledge-base/'}
          </button>
        </div>

        <div className="flex flex-col md:flex-row gap-3">
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            required
            className="flex-1 rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white"
          />
          <button
            type="submit"
            disabled={querying}
            className="px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-xs font-semibold text-white cursor-pointer shrink-0"
          >
            {querying ? 'Searching...' : 'Run RAG Query'}
          </button>
        </div>

        <label className="inline-flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
          <input
            type="checkbox"
            checked={synthesizeAnswer}
            onChange={(e) => setSynthesizeAnswer(e.target.checked)}
            className="accent-emerald-500"
          />
          Synthesize grounded explanation with Gemini API
        </label>

        {queryResult && (
          <div className="space-y-3 pt-2 border-t border-slate-800">
            <div className="text-xs text-slate-400">
              Retrieval mode:{' '}
              <span className="font-mono text-emerald-300">{queryResult.retrievalMode}</span>
            </div>

            {queryResult.synthesizedAnswer && (
              <div className="rounded-lg border border-emerald-500/30 bg-emerald-950/20 p-3.5 text-sm text-slate-200 whitespace-pre-wrap">
                {queryResult.synthesizedAnswer}
              </div>
            )}

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              {queryResult.citations.map((c) => (
                <div
                  key={c.chunkId}
                  className="rounded-lg border border-slate-800 bg-slate-950/70 p-3 space-y-1.5"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-semibold text-emerald-300">{c.standardName}</span>
                    <span className="text-xs font-mono text-slate-400">
                      score {(c.similarityScore * 100).toFixed(1)}%
                    </span>
                  </div>
                  <p className="text-xs font-medium text-white">{c.sectionTitle}</p>
                  <p className="text-xs text-slate-400 line-clamp-4">{c.snippet}</p>
                </div>
              ))}
            </div>
          </div>
        )}
      </form>

      {/* Upload PDF Document */}
      <form
        onSubmit={handleUploadPdf}
        className="rounded-xl border border-slate-800 bg-slate-900/50 p-5 space-y-4"
      >
        <div>
          <h3 className="text-sm font-semibold text-white flex items-center gap-2">
            <FileText className="h-4 w-4 text-emerald-400" />
            Upload PDF Standard or Policy (e.g., NIST SP 800-207, AWS IAM PDF)
          </h3>
          <p className="text-xs text-slate-400 mt-0.5">
            Extracts text page-by-page, chunks into bounded sections, and embeds into pgvector
          </p>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4 items-center">
          <input
            type="file"
            accept=".pdf,application/pdf"
            onChange={(e) => setPdfFile(e.target.files?.[0] ?? null)}
            required
            className="rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-300 file:mr-3 file:rounded file:border-0 file:bg-slate-800 file:px-2.5 file:py-1 file:text-xs file:font-semibold file:text-white"
          />
          <input
            value={pdfStandardName}
            onChange={(e) => setPdfStandardName(e.target.value)}
            placeholder="Standard / Policy Name"
            required
            className="rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white"
          />
        </div>
        <div className="flex justify-end">
          <button
            type="submit"
            disabled={uploadingPdf || !pdfFile}
            className="px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-xs font-semibold text-white cursor-pointer"
          >
            {uploadingPdf ? 'Extracting & Indexing PDF...' : 'Upload & Index PDF'}
          </button>
        </div>
      </form>

      {/* Upload Custom Org Policy */}
      <form
        onSubmit={handleUploadPolicy}
        className="rounded-xl border border-slate-800 bg-slate-900/50 p-5 space-y-4"
      >
        <h3 className="text-sm font-semibold text-white flex items-center gap-2">
          <Upload className="h-4 w-4 text-emerald-400" />
          Upload Organizational Policy Markdown
        </h3>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <input
            value={sourceName}
            onChange={(e) => setSourceName(e.target.value)}
            placeholder="Source filename"
            required
            className="rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white font-mono"
          />
          <input
            value={standardName}
            onChange={(e) => setStandardName(e.target.value)}
            placeholder="Standard / Policy Name"
            required
            className="rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white"
          />
        </div>
        <textarea
          value={markdownContent}
          onChange={(e) => setMarkdownContent(e.target.value)}
          rows={3}
          required
          className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white font-mono"
        />
        <div className="flex justify-end">
          <button
            type="submit"
            disabled={uploading}
            className="px-4 py-2 rounded-lg bg-slate-800 hover:bg-slate-700 disabled:opacity-50 text-xs font-semibold text-white cursor-pointer"
          >
            {uploading ? 'Uploading...' : 'Index Policy Rule'}
          </button>
        </div>
      </form>

      {/* Indexed Chunks */}
      <div className="rounded-xl border border-slate-800 bg-slate-900/40 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
          <h3 className="text-sm font-semibold text-white flex items-center gap-2">
            <BookOpen className="h-4 w-4 text-emerald-400" />
            Indexed Knowledge Base Chunks
          </h3>
          <span className="text-xs text-slate-400">{chunks.length} chunks</span>
        </div>

        {chunks.length === 0 ? (
          <div className="p-6 text-sm text-slate-400">
            No policy chunks indexed yet. Click &quot;Sync knowledge-base/&quot; above to index NIST SP 800-207, AWS IAM, and Org Policies.
          </div>
        ) : (
          <ul className="divide-y divide-slate-800">
            {chunks.map((chunk) => (
              <li key={chunk.id} className="p-4 space-y-1">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <span className="text-xs px-2 py-0.5 rounded bg-emerald-500/15 text-emerald-300 border border-emerald-500/30">
                      {chunk.standardName}
                    </span>
                    <span className="text-sm font-medium text-white">{chunk.sectionTitle}</span>
                  </div>
                  <span className="text-xs font-mono text-slate-400">
                    {chunk.hasEmbedding ? 'pgvector: embedded' : 'keyword-only'}
                  </span>
                </div>
                <p className="text-xs text-slate-400">{chunk.content}</p>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}
