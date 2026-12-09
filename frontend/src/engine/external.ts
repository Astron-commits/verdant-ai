// Consulta en tiempo real a GBIF desde el navegador (API pública y abierta, con CORS habilitado:
// https://techdocs.gbif.org/en/openapi/). Si la red falla, el informe sigue con la base local y lo indica.
import type { SourceStatus } from '../types';
import type { Evidence } from './analysis';

const GBIF = 'https://api.gbif.org/v1';
const NAME = 'GBIF — Global Biodiversity Information Facility';
const TIMEOUT_MS = 8000;
const MAX_QUERIES = 5;
const cache = new Map<string, Evidence[]>();

async function gbifMatch(term: string): Promise<Evidence[]> {
  const key = term.toLowerCase().trim();
  const hit = cache.get(key);
  if (hit) return hit;
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const res = await fetch(`${GBIF}/species/match?verbose=false&name=${encodeURIComponent(term)}`, { signal: controller.signal });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    const n = await res.json() as Record<string, unknown>;
    const found: Evidence[] = n.usageKey && n.matchType !== 'NONE'
      ? [{ sourceCode: 'GBIF', sourceName: NAME, title: 'GBIF: ' + String(n.scientificName ?? term), url: `https://www.gbif.org/species/${n.usageKey}` }]
      : [];
    cache.set(key, found);
    return found;
  } finally {
    clearTimeout(timer);
  }
}

export interface ExternalOutcome { evidence: Evidence[]; statuses: SourceStatus[] }

export async function searchExternal(plants: string[], agents: string[]): Promise<ExternalOutcome> {
  const terms = [...new Set([...plants, ...agents].map((t) => t.trim()).filter(Boolean))].slice(0, MAX_QUERIES);
  if (terms.length === 0) {
    return { evidence: [], statuses: [{ sourceCode: 'GBIF', sourceName: NAME, ok: false, results: 0, message: 'Sin consultas necesarias' }] };
  }
  const results = await Promise.allSettled(terms.map(gbifMatch));
  const seen = new Set<string>();
  const evidence: Evidence[] = [];
  let failures = 0;
  for (const r of results) {
    if (r.status === 'rejected') { failures++; continue; }
    for (const e of r.value) if (!seen.has(e.url)) { seen.add(e.url); evidence.push(e); }
  }
  const ok = failures < terms.length;
  const message = !ok ? 'No respondió o no es accesible desde tu conexión' : `${evidence.length} resultado(s)`;
  return { evidence, statuses: [{ sourceCode: 'GBIF', sourceName: NAME, ok, results: evidence.length, message }] };
}
