// Edición estática: misma interfaz que el cliente HTTP, pero todo se ejecuta en el navegador.
// Las fotos nunca salen del dispositivo; los análisis viven en memoria mientras la pestaña está abierta.
import type {
  AnalysisResult, ApiErrorBody, CompleteReport, KbProblem, KbSource, KbSpecies, Page,
  PlatformStatus, QuickReport,
} from '../types';
import { complete, evaluate, externalTerms, initial, quick, type Evaluation } from './analysis';
import { searchExternal } from './external';
import { preparePhoto } from './imageFeatures';
import type { Progress } from './vision';
import { PROBLEMS, SOURCES, SPECIES, searchLink, type ProblemInfo, type SourceInfo, type SpeciesInfo } from './kb';

export const MAX_FILE_MB = 8;
const PAGE_SIZE = 12;
const ACCEPTED = /^(image\/(jpeg|png|webp))$/;
const BUILD_DATE = new Date().toISOString();

export class LocalError extends Error {
  readonly body: ApiErrorBody;
  readonly status: number;
  constructor(status: number, body: ApiErrorBody) {
    super(body.message);
    this.status = status;
    this.body = body;
  }
}

interface Stored {
  result: AnalysisResult; evaluation: Evaluation; photo: string | null;
  quick?: QuickReport; complete?: CompleteReport; pdfUrl?: string;
}
const analyses = new Map<string, Stored>();

function load(id: string): Stored {
  const a = analyses.get(id);
  if (!a) throw new LocalError(404, { code: 'NOT_FOUND', message: 'El análisis ya no está disponible. Vuelve a realizarlo.', retryable: false });
  return a;
}
function requireCompleted(a: Stored) {
  if (a.result.status !== 'COMPLETED') {
    throw new LocalError(409, { code: 'REPORT_NOT_READY', message: 'Este análisis necesita fotografías adicionales antes de generar un informe.', retryable: false });
  }
}

const uuid = () => (crypto.randomUUID ? crypto.randomUUID()
  : 'xxxxxxxx-xxxx-4xxx-8xxx-xxxxxxxxxxxx'.replace(/x/g, () => Math.floor(Math.random() * 16).toString(16)));

function sourceDto(s: SourceInfo, term: string | null): KbSource {
  return { code: s.code, name: s.name, url: s.url, type: s.sourceType, specialty: s.specialty, reliability: s.reliability,
    apiConnector: s.apiConnector, lastReviewed: s.lastReviewed, link: searchLink(s, term) };
}
function speciesDto(s: SpeciesInfo, withRelated: boolean): KbSpecies {
  return {
    id: s.id, scientificName: s.scientificName, commonName: s.commonName, otherCommonNames: s.otherCommonNames, family: s.family,
    genus: s.genus, description: s.description, morphology: s.morphology, leaves: s.leaves, flowersFruits: s.flowersFruits,
    distribution: s.distribution, growingConditions: s.growingConditions, taxonomyVerified: s.taxonomyVerified,
    verificationNote: 'Ficha de la base local; la taxonomía no se ha verificado automáticamente con GBIF en esta edición.',
    gbifKey: null, sources: s.sources.map((x) => sourceDto(x, s.scientificName.replace(' spp.', ''))), updatedAt: BUILD_DATE,
    relatedProblems: withRelated ? PROBLEMS.filter((p) => p.speciesIds.has(s.id)).map((p) => p.name) : [],
  };
}
function problemDto(p: ProblemInfo): KbProblem {
  return {
    id: p.dbId, kind: p.kind, name: p.name, scientificName: p.scientificName, type: p.type, causalAgent: p.causalAgent,
    symptoms: p.symptoms, hostsNote: p.hostsNote, affectedSpecies: p.affectedSpecies, favorableConditions: p.favorableConditions,
    prevention: p.prevention, treatment: p.treatment, sources: p.sources.map((x) => sourceDto(x, p.causalAgent ?? p.name)),
    updatedAt: BUILD_DATE,
  };
}

const like = (q: string, ...fields: (string | null)[]) => {
  const t = q.trim().slice(0, 80).toLowerCase();
  return !t || fields.some((f) => (f ?? '').toLowerCase().includes(t));
};
function page<T, R>(items: T[], p: number, map: (t: T) => R): Page<R> {
  const n = Math.max(0, p);
  return { items: items.slice(n * PAGE_SIZE, (n + 1) * PAGE_SIZE).map(map), page: n, totalPages: Math.ceil(items.length / PAGE_SIZE), total: items.length };
}
const byText = <T>(key: (t: T) => string) => (a: T, b: T) => key(a).localeCompare(key(b), 'es');

const tick = () => new Promise((r) => setTimeout(r, 0));

export const localApi = {
  status: async (): Promise<PlatformStatus> => ({
    analysisAvailable: true, analysisMode: 'AUTOMATICO_NAVEGADOR',
    analysisDescription: 'Análisis automático de las fotos con modelos de reconocimiento de plantas (Pl@ntNet, MobileCLIP y un modelo '
      + 'de enfermedades de hoja) ejecutados en tu navegador, contrastado con la base de conocimiento botánica. Las fotos no se envían a ningún servidor.',
    maxFileMb: MAX_FILE_MB, photoRetentionMinutes: 0, analysesPerDayPerIp: 0,
    externalSources: [{ code: 'GBIF', name: 'GBIF — Global Biodiversity Information Facility', enabled: true }],
  }),

  analyze: async (files: { file: File; slot: number }[], onProgress?: Progress): Promise<AnalysisResult> => {
    if (files.length === 0) throw invalid(['Debes subir al menos una fotografía de la planta.']);
    if (files.length > 3) throw invalid(['Puedes subir como máximo tres fotografías.']);
    const problems: string[] = [];
    const prepared = [];
    for (const f of files) {
      const slot = f.slot >= 1 && f.slot <= 3 ? f.slot : 1;
      const label = `Fotografía ${slot}`;
      if (f.file.size === 0) { problems.push(`${label}: el archivo está vacío.`); continue; }
      if (f.file.size > MAX_FILE_MB * 1024 * 1024) { problems.push(`${label}: supera el tamaño máximo de ${MAX_FILE_MB} MB.`); continue; }
      if (f.file.type && !ACCEPTED.test(f.file.type)) { problems.push(`${label}: formato no admitido. Usa JPG, JPEG, PNG o WEBP.`); continue; }
      try {
        await tick();
        prepared.push(await preparePhoto(f.file, slot));
      } catch (e) {
        problems.push((e as Error).message);
      }
    }
    if (problems.length) throw invalid(problems);
    prepared.sort((a, b) => a.slot - b.slot);
    let vision;
    try {
      const { analyzePhotos } = await import('./vision');
      vision = await analyzePhotos(prepared.map((p) => ({ slot: p.slot, canvas: p.canvas })), onProgress);
    } catch (e) {
      throw new LocalError(503, { code: 'MODELS_UNAVAILABLE', retryable: true,
        message: 'No se pudieron cargar los modelos de reconocimiento. Comprueba tu conexión a internet y vuelve a intentarlo.',
        details: [(e as Error).message] });
    }
    onProgress?.('Consultando la base de conocimiento botánica', 1);
    if (typeof location !== 'undefined' && location.search.includes('debug')) (globalThis as Record<string, unknown>).__verdantVision = vision;
    const ev = evaluate(prepared.map((p) => p.features), vision);
    const id = uuid();
    const result = initial(id, ev);
    analyses.set(id, { result, evaluation: ev, photo: prepared[0]?.jpegDataUrl ?? null });
    return result;
  },

  quickReport: async (id: string): Promise<QuickReport> => {
    const a = load(id);
    requireCompleted(a);
    a.quick ??= quick(a.result);
    return a.quick;
  },

  completeReport: async (id: string): Promise<CompleteReport> => {
    const a = load(id);
    requireCompleted(a);
    if (a.complete) return a.complete;
    const ev = a.evaluation;
    const { plants, agents } = externalTerms(ev);
    const ext = await searchExternal(plants, agents);
    const notices = [...a.result.notices];
    if (ext.evidence.length === 0 && (plants.length || agents.length)) {
      notices.push('No se obtuvo información de fuentes externas en este análisis; el informe se basa en la base de conocimiento local.');
    }
    const report = complete(a.result, ev, ext.evidence, ext.statuses, notices);
    // El generador de PDF se carga solo cuando hace falta; el PDF queda listo para "Ver" y "Descargar".
    const { buildPdf } = await import('./pdf');
    a.pdfUrl = URL.createObjectURL(buildPdf(report, a.photo).blob);
    a.complete = report;
    return report;
  },

  /** Devuelve un enlace local (blob:) al PDF generado en el navegador. */
  pdfUrl: (id: string, _download = false): string => {
    const a = load(id);
    if (!a.pdfUrl) throw new LocalError(409, { code: 'REPORT_NOT_READY', message: 'Primero genera el informe completo para poder descargar el PDF.', retryable: false });
    return a.pdfUrl;
  },

  species: async (q: string, p: number) => page(
    SPECIES.filter((s) => like(q, s.scientificName, s.commonName, s.otherCommonNames, s.family)).sort(byText((s) => s.scientificName)),
    p, (s) => speciesDto(s, false)),
  speciesById: async (id: number) => {
    const s = SPECIES.find((x) => x.id === id);
    if (!s) throw new LocalError(404, { code: 'NOT_FOUND', message: 'Especie no encontrada.', retryable: false });
    return speciesDto(s, true);
  },
  diseases: async (q: string, p: number) => page(
    PROBLEMS.filter((x) => x.kind === 'ENFERMEDAD' && like(q, x.name, x.causalAgent, x.symptoms, x.keywords)).sort(byText((x) => x.name)),
    p, problemDto),
  pests: async (q: string, p: number) => page(
    PROBLEMS.filter((x) => x.kind === 'PLAGA' && like(q, x.name, x.scientificName, x.symptoms, x.keywords)).sort(byText((x) => x.name)),
    p, problemDto),
  sources: async (): Promise<KbSource[]> => [...SOURCES]
    .sort((a, b) => b.reliability - a.reliability || a.name.localeCompare(b.name, 'es')).map((s) => sourceDto(s, null)),
  stats: async (): Promise<Record<string, number>> => ({
    species: SPECIES.length, diseases: PROBLEMS.filter((p) => p.kind === 'ENFERMEDAD').length,
    pests: PROBLEMS.filter((p) => p.kind === 'PLAGA').length, sources: SOURCES.length,
  }),
};

function invalid(details: string[]) {
  return new LocalError(400, { code: 'INVALID_IMAGE', message: 'Algunas imágenes no se pudieron procesar.', details, retryable: false });
}
