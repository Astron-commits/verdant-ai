import type {
  AnalysisResult, ApiErrorBody, CompleteReport, KbProblem, KbSource, KbSpecies, Observation, ObservationCatalog, Page,
  PlatformStatus, QuickReport, SpeciesOption,
} from '../types';

import { localApi, LocalError } from '../engine/localApi';

const BASE = (import.meta.env.VITE_API_BASE as string | undefined) ?? '';
/** Edición estática (GitHub Pages): todo el análisis se ejecuta en el navegador, sin servidor. */
export const STATIC_MODE = import.meta.env.VITE_STATIC === 'true';

export class ApiError extends Error {
  readonly body: ApiErrorBody;
  readonly status: number;
  constructor(status: number, body: ApiErrorBody) {
    super(body.message);
    this.status = status;
    this.body = body;
  }
}

async function request<T>(path: string, init?: RequestInit, timeoutMs = 180_000): Promise<T> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  let res: Response;
  try {
    res = await fetch(BASE + path, { ...init, signal: controller.signal });
  } catch (e) {
    const aborted = (e as Error).name === 'AbortError';
    throw new ApiError(0, {
      code: aborted ? 'TIMEOUT' : 'NETWORK',
      message: aborted
        ? 'La solicitud tardó demasiado. Puedes reintentar.'
        : 'No se pudo conectar con el servidor de VERDANT AI. Si la página estuvo inactiva, el servidor puede tardar '
          + 'hasta un minuto en despertar: espera unos segundos y reintenta.',
      retryable: true,
    });
  } finally {
    clearTimeout(timer);
  }
  if (!res.ok) {
    let body: ApiErrorBody;
    try {
      body = await res.json();
    } catch {
      body = { code: 'HTTP_' + res.status, message: 'El servidor respondió con un error (' + res.status + ').', retryable: res.status >= 500 };
    }
    throw new ApiError(res.status, body);
  }
  return res.json() as Promise<T>;
}

const httpApi = {
  status: () => request<PlatformStatus>('/api/status', undefined, 15_000),

  analyze: (files: { file: File; slot: number }[], observation: Observation) => {
    const form = new FormData();
    for (const f of files) {
      form.append('images', f.file, f.file.name);
      form.append('slots', String(f.slot));
    }
    form.append('observation', JSON.stringify(observation));
    return request<AnalysisResult>('/api/analyses', { method: 'POST', body: form });
  },

  quickReport: (id: string) => request<QuickReport>(`/api/analyses/${id}/quick-report`, { method: 'POST' }),
  completeReport: (id: string) => request<CompleteReport>(`/api/analyses/${id}/complete-report`, { method: 'POST' }, 300_000),
  pdfUrl: (id: string, download = false) => `${BASE}/api/analyses/${id}/report.pdf${download ? '?download=true' : ''}`,

  species: (q: string, page: number) => request<Page<KbSpecies>>(`/api/knowledge/species?q=${encodeURIComponent(q)}&page=${page}`),
  speciesById: (id: number) => request<KbSpecies>(`/api/knowledge/species/${id}`),
  diseases: (q: string, page: number) => request<Page<KbProblem>>(`/api/knowledge/diseases?q=${encodeURIComponent(q)}&page=${page}`),
  pests: (q: string, page: number) => request<Page<KbProblem>>(`/api/knowledge/pests?q=${encodeURIComponent(q)}&page=${page}`),
  sources: () => request<KbSource[]>('/api/knowledge/sources'),
  observationCatalog: () => request<ObservationCatalog>('/api/knowledge/observation-catalog', undefined, 60_000),
  speciesIndex: () => request<SpeciesOption[]>('/api/knowledge/species-index', undefined, 60_000),
  stats: () => request<Record<string, number>>('/api/knowledge/stats'),
};

export const api: typeof httpApi = STATIC_MODE ? localApi : httpApi;

/** Error con cuerpo JSON uniforme, venga del servidor o del motor local. */
export function errorBody(e: unknown): ApiErrorBody | null {
  return e instanceof ApiError || e instanceof LocalError ? e.body : null;
}
