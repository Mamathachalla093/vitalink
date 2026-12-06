let token: string | null = null;

async function auth(): Promise<string> {
  if (!token) {
    const r = await fetch('/dev/token?user=admin.ali&roles=ADMIN,CLINICIAN', { method: 'POST' });
    token = (await r.json()).access_token;
  }
  return token!;
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await fetch(path, { ...init, headers: { ...(init.headers ?? {}), Authorization: `Bearer ${await auth()}` } });
  if (!res.ok) throw new Error(`${res.status} ${await res.text()}`);
  return res.json();
}

export interface Chunk { id: string; text: string; source: string; section?: string; score: number; }
export interface SearchTrace { dense: Chunk[]; lexical: Chunk[]; fused: Chunk[]; reranked: Chunk[]; }
export interface KnowledgeDoc { title: string; doc_type: string; chunking: string; chunk_count: number; ingested_at: string; }
export interface EvalReport { questions: number; scores: { mode: string; recallAt5: number; mrr: number }[]; }
