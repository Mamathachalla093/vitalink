import { useEffect, useState } from 'react';
import { api, Chunk, EvalReport, KnowledgeDoc, SearchTrace } from './api';

/**
 * Knowledge Ops console (React): lets clinical informatics staff manage the RAG corpus and
 * SEE why the copilot answered the way it did — dense vs lexical vs fused vs reranked results.
 */
export function App() {
  const [docs, setDocs] = useState<KnowledgeDoc[]>([]);
  const [query, setQuery] = useState('E-07 bluetooth');
  const [trace, setTrace] = useState<SearchTrace | null>(null);
  const [report, setReport] = useState<EvalReport | null>(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  const load = () => api<KnowledgeDoc[]>('/api/knowledge').then(setDocs).catch(e => setError(String(e)));
  useEffect(() => { load(); }, []);

  async function run<T>(label: string, fn: () => Promise<T>) {
    setBusy(label); setError('');
    try { return await fn(); } catch (e) { setError(String(e)); } finally { setBusy(''); }
  }

  async function upload(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = new FormData(e.currentTarget);
    await run('Ingesting…', () => api('/api/knowledge', { method: 'POST', body: form }));
    load();
  }

  const search = () => run('Searching…', () => api<SearchTrace>('/api/knowledge/search', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ query }),
  }).then(setTrace));

  const evaluate = () => run('Evaluating…', () => api<EvalReport>('/api/knowledge/evaluate', { method: 'POST' }).then(setReport));

  return (
    <div style={{ fontFamily: 'system-ui, sans-serif', padding: 24, maxWidth: 1400, margin: '0 auto', color: '#1d2430' }}>
      <h1 style={{ fontSize: 22 }}>VitalLink · Knowledge Ops</h1>
      {busy && <p>{busy}</p>}
      {error && <p style={{ color: '#b3261e' }}>{error}</p>}

      <section style={card}>
        <h2 style={h2}>Corpus</h2>
        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 14 }}>
          <thead><tr>{['Title', 'Type', 'Chunking', 'Chunks', 'Ingested'].map(h => <th key={h} style={th}>{h}</th>)}</tr></thead>
          <tbody>{docs.map(d => (
            <tr key={d.title}><td style={td}>{d.title}</td><td style={td}>{d.doc_type}</td><td style={td}>{d.chunking}</td>
              <td style={td}>{d.chunk_count}</td><td style={td}>{new Date(d.ingested_at).toLocaleString()}</td></tr>))}
          </tbody>
        </table>
        <form onSubmit={upload} style={{ display: 'flex', gap: 12, marginTop: 12, alignItems: 'center' }}>
          <input type="file" name="file" accept=".pdf,.docx,.md,.txt,.html" required />
          <select name="docType">{['DEVICE_IFU', 'CARE_PROTOCOL', 'SOP', 'FAQ'].map(t => <option key={t}>{t}</option>)}</select>
          <select name="chunking"><option>SECTION_AWARE</option><option>FIXED_TOKEN</option></select>
          <button>Ingest</button>
        </form>
      </section>

      <section style={card}>
        <h2 style={h2}>Retrieval debugger</h2>
        <div style={{ display: 'flex', gap: 8 }}>
          <input value={query} onChange={e => setQuery(e.target.value)} style={{ flex: 1, padding: 6 }} />
          <button onClick={search}>Search</button>
        </div>
        {trace && (
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: 12, marginTop: 12 }}>
            <Column title="Dense (pgvector)" items={trace.dense} />
            <Column title="Lexical (tsvector)" items={trace.lexical} />
            <Column title="Fused (RRF)" items={trace.fused} />
            <Column title="Reranked (LLM)" items={trace.reranked} />
          </div>
        )}
      </section>

      <section style={card}>
        <h2 style={h2}>Evaluation (golden set)</h2>
        <button onClick={evaluate}>Run evaluation</button>
        {report && (
          <table style={{ marginTop: 12, fontSize: 14 }}>
            <thead><tr><th style={th}>Mode</th><th style={th}>Recall@5</th><th style={th}>MRR</th></tr></thead>
            <tbody>{report.scores.map(s => (
              <tr key={s.mode}><td style={td}>{s.mode}</td><td style={td}>{s.recallAt5.toFixed(2)}</td><td style={td}>{s.mrr.toFixed(2)}</td></tr>))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  );
}

function Column({ title, items }: { title: string; items: Chunk[] }) {
  return (
    <div>
      <h3 style={{ fontSize: 14 }}>{title} <span style={{ color: '#5f6b7a' }}>({items.length})</span></h3>
      {items.slice(0, 8).map((c, i) => (
        <div key={c.id + i} style={{ border: '1px solid #e3e7ed', borderRadius: 8, padding: 8, marginBottom: 8, fontSize: 12 }}>
          <strong>#{i + 1} {c.source}</strong> <span style={{ color: '#5f6b7a' }}>{c.score.toFixed(3)}</span>
          {c.section && <div style={{ color: '#0f6e6e' }}>{c.section}</div>}
          <div>{c.text.slice(0, 180)}…</div>
        </div>
      ))}
    </div>
  );
}

const card: React.CSSProperties = { background: '#fff', border: '1px solid #e3e7ed', borderRadius: 10, padding: 16, marginBottom: 16 };
const h2: React.CSSProperties = { fontSize: 17, marginTop: 0 };
const th: React.CSSProperties = { textAlign: 'left', borderBottom: '1px solid #e3e7ed', padding: 6 };
const td: React.CSSProperties = { borderBottom: '1px solid #f0f2f5', padding: 6 };
