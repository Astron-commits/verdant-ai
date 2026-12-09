// Reconocimiento visual en el navegador con ONNX Runtime Web (las fotos no salen del dispositivo).
//  - Pl@ntNet MobileNetV4 (PlantCLEF 2024): especie entre 7 806 plantas.
//  - MobileCLIP-S0 (codificador de imagen): qué muestra la foto (hoja, flor, persona…) y especies de la base local
//    que Pl@ntNet no cubre, comparando con vectores de texto precalculados (public/models/clip-classes.json).
//  - MobileNetV2 PlantVillage: enfermedades o estado sano en hojas de 14 cultivos (solo en fotos de hojas).
import * as ort from 'onnxruntime-web/wasm';
import type { ClefPrediction, ClipPrediction, DiseasePrediction, OrganCode, PhotoVision, VisualFindings } from '../types';
import { DISEASE_LABELS, DISEASE_MODEL } from './diseaseLabels';

const BASE = (import.meta.env.BASE_URL || '/') + 'models/';
ort.env.wasm.wasmPaths = (import.meta.env.BASE_URL || '/') + 'ort/';
ort.env.wasm.numThreads = typeof crossOriginIsolated !== 'undefined' && crossOriginIsolated ? Math.min(4, navigator.hardwareConcurrency || 1) : 1;

const CACHE = 'verdant-modelos-v1';
export const MODEL_FILES = {
  clef: { url: BASE + 'plantclef-mnv4s-fp16.onnx', mb: 25, name: 'Pl@ntNet MobileNetV4-Conv-S (PlantCLEF 2024)' },
  clip: { url: BASE + 'mobileclip-s0-vision-fp16.onnx', mb: 23, name: 'MobileCLIP-S0 (Apple)' },
  disease: { url: DISEASE_MODEL.url, mb: 5, name: DISEASE_MODEL.name },
};
export type Progress = (step: string, fraction: number | null) => void;

async function fetchCached(url: string, onBytes: (loaded: number, total: number) => void): Promise<ArrayBuffer> {
  let cache: Cache | null = null;
  try { cache = await caches.open(CACHE); } catch { cache = null; }
  const hit = cache ? await cache.match(url) : undefined;
  if (hit) return hit.arrayBuffer();
  const res = await fetch(url);
  if (!res.ok || !res.body) throw new Error(`No se pudo descargar ${url} (HTTP ${res.status})`);
  const total = Number(res.headers.get('content-length')) || 0;
  const reader = res.body.getReader();
  const chunks: Uint8Array[] = [];
  let loaded = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    chunks.push(value); loaded += value.length; onBytes(loaded, total);
  }
  const buf = new Uint8Array(loaded);
  let off = 0;
  for (const c of chunks) { buf.set(c, off); off += c.length; }
  if (cache) { try { await cache.put(url, new Response(buf, { headers: { 'content-type': 'application/octet-stream' } })); } catch { /* sin espacio */ } }
  return buf.buffer;
}

interface ClipClasses { scale: number; species: { key: string; kb: string | null; es: string | null; inClef: boolean; emb: string }[]; organs: { code: OrganCode; emb: string }[] }
interface ClefLabels { species: string[]; genus: string[]; family: string[] }
interface Loaded {
  clef: ort.InferenceSession; clip: ort.InferenceSession; disease: ort.InferenceSession | null;
  clipClasses: { key: string; kb: string | null; es: string | null; inClef: boolean; v: Float32Array }[];
  organs: { code: OrganCode; v: Float32Array }[]; scale: number; clefLabels: ClefLabels; kbIndex: Map<string, number[]>;
}
let loading: Promise<Loaded> | null = null;

const decode = (b64: string) => { const bin = atob(b64); const u = new Uint8Array(bin.length); for (let i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i); return new Float32Array(u.buffer); };
const binomial = (s: string) => s.replace(/\s+/g, ' ').replace('× ', '×').split(' ').slice(0, 2).join(' ').replace('×', '× ');

/** Carga (una sola vez) los tres modelos. La primera visita descarga ~53 MB; después se usan desde la caché del navegador. */
export function loadModels(progress?: Progress): Promise<Loaded> {
  if (!loading) {
    loading = (async () => {
      const [clipJson, clefLabels] = await Promise.all([
        fetch(BASE + 'clip-classes.json').then((r) => r.json() as Promise<ClipClasses>),
        fetch(BASE + 'plantclef-labels.json').then((r) => r.json() as Promise<ClefLabels>),
      ]);
      const sizes = { clef: MODEL_FILES.clef.mb, clip: MODEL_FILES.clip.mb, disease: MODEL_FILES.disease.mb };
      const done = { clef: 0, clip: 0, disease: 0 };
      const total = sizes.clef + sizes.clip + sizes.disease;
      const report = () => progress?.('Preparando los modelos de reconocimiento (solo la primera vez)',
        Math.min(1, (done.clef + done.clip + done.disease) / total));
      const get = (k: keyof typeof done) => fetchCached(MODEL_FILES[k].url, (l, t) => { done[k] = sizes[k] * (t ? l / t : 0.5); report(); });
      const opts: ort.InferenceSession.SessionOptions = { executionProviders: ['wasm'], graphOptimizationLevel: 'all' };
      const [clefBuf, clipBuf] = await Promise.all([get('clef'), get('clip')]);
      let disease: ort.InferenceSession | null = null;
      try { disease = await ort.InferenceSession.create(new Uint8Array(await get('disease')), opts); } catch { disease = null; }
      const clef = await ort.InferenceSession.create(new Uint8Array(clefBuf), opts);
      const clip = await ort.InferenceSession.create(new Uint8Array(clipBuf), opts);
      const kbIndex = new Map<string, number[]>();
      for (const s of clipJson.species) {
        if (!s.kb || !s.inClef) continue;
        const genusOnly = s.kb.endsWith('spp.');
        const g = s.kb.split(' ')[0];
        const idx: number[] = [];
        clefLabels.species.forEach((n, i) => { if (genusOnly ? clefLabels.genus[i] === g : binomial(n) === s.kb) idx.push(i); });
        kbIndex.set(s.kb, idx);
      }
      return {
        clef, clip, disease, clefLabels, kbIndex, scale: clipJson.scale,
        clipClasses: clipJson.species.map((s) => ({ key: s.key, kb: s.kb, es: s.es, inClef: s.inClef, v: decode(s.emb) })),
        organs: clipJson.organs.map((o) => ({ code: o.code, v: decode(o.emb) })),
      };
    })();
    loading.catch(() => { loading = null; });
  }
  return loading;
}

// ------------------------------------------------------------------ preprocesado

function resizeTo(src: HTMLCanvasElement, w: number, h: number, sx = 0, sy = 0, sw = src.width, sh = src.height): ImageData {
  const c = document.createElement('canvas');
  c.width = w; c.height = h;
  const ctx = c.getContext('2d')!;
  ctx.imageSmoothingEnabled = true; ctx.imageSmoothingQuality = 'high';
  ctx.drawImage(src, sx, sy, sw, sh, 0, 0, w, h);
  return ctx.getImageData(0, 0, w, h);
}
/** Redimensiona el lado corto a `short` y recorta el centro a `crop`×`crop` (como los procesadores de Hugging Face). */
function centerCrop(src: HTMLCanvasElement, short: number, crop: number): ImageData {
  const k = short / Math.min(src.width, src.height);
  const cw = crop / k, ch = crop / k;
  return resizeTo(src, crop, crop, (src.width - cw) / 2, (src.height - ch) / 2, cw, ch);
}
function toTensor(img: ImageData, mean: number[], std: number[]): ort.Tensor {
  const { data, width, height } = img;
  const n = width * height;
  const out = new Float32Array(3 * n);
  for (let i = 0; i < n; i++) {
    for (let c = 0; c < 3; c++) out[c * n + i] = (data[i * 4 + c] / 255 - mean[c]) / std[c];
  }
  return new ort.Tensor('float32', out, [1, 3, height, width]);
}
function softmax(v: ArrayLike<number>, scale = 1): Float32Array {
  let mx = -Infinity;
  for (let i = 0; i < v.length; i++) mx = Math.max(mx, v[i] * scale);
  const out = new Float32Array(v.length);
  let z = 0;
  for (let i = 0; i < v.length; i++) { out[i] = Math.exp(v[i] * scale - mx); z += out[i]; }
  for (let i = 0; i < v.length; i++) out[i] /= z;
  return out;
}
const dot = (a: Float32Array, b: Float32Array) => { let s = 0; for (let i = 0; i < a.length; i++) s += a[i] * b[i]; return s; };
const topK = (p: Float32Array, k: number) => [...p.keys()].sort((a, b) => p[b] - p[a]).slice(0, k);
const r3 = (x: number) => Math.round(x * 1000) / 1000;

// ------------------------------------------------------------------ análisis de una foto

async function analyzePhoto(m: Loaded, slot: number, canvas: HTMLCanvasElement): Promise<PhotoVision> {
  // MobileCLIP: qué muestra la foto y especies por similitud con los textos precalculados.
  const clipOut = await m.clip.run({ pixel_values: toTensor(centerCrop(canvas, 256, 256), [0, 0, 0], [1, 1, 1]) });
  const emb = clipOut.image_embeds.data as Float32Array;
  const norm = Math.hypot(...emb);
  const e = Float32Array.from(emb, (x) => x / norm);
  const organP = softmax(m.organs.map((o) => dot(o.v, e)), m.scale);
  const organs = m.organs.map((o, i) => ({ code: o.code, prob: r3(organP[i]) })).sort((a, b) => b.prob - a.prob);
  const clipP = softmax(m.clipClasses.map((c) => dot(c.v, e)), m.scale);
  const clip: ClipPrediction[] = topK(clipP, 5).map((i) => ({ key: m.clipClasses[i].key, kb: m.clipClasses[i].kb, es: m.clipClasses[i].es, prob: r3(clipP[i]) }));
  // Pl@ntNet: especie entre 7 806.
  const clefOut = await m.clef.run({ pixel_values: toTensor(resizeTo(canvas, 512, 512), [0.485, 0.456, 0.406], [0.229, 0.224, 0.225]) });
  const cp = softmax(clefOut.logits.data as Float32Array);
  const clef: ClefPrediction[] = topK(cp, 5).map((i) => ({ species: m.clefLabels.species[i], genus: m.clefLabels.genus[i], family: m.clefLabels.family[i], prob: r3(cp[i]) }));
  const clefKb: Record<string, number> = {};
  m.kbIndex.forEach((idx, kb) => { let s = 0; for (const i of idx) s += cp[i]; if (s >= 0.01) clefKb[kb] = r3(s); });
  const fam = new Map<string, number>();
  cp.forEach((p, i) => { const f = m.clefLabels.family[i]; fam.set(f, (fam.get(f) ?? 0) + p); });
  const [tf, tp] = [...fam.entries()].sort((a, b) => b[1] - a[1])[0];
  // Enfermedades de hoja (PlantVillage): solo si la foto muestra hojas de cerca.
  let disease: DiseasePrediction | null = null;
  let diseaseTop3: DiseasePrediction[] = [];
  if (m.disease && organs[0].code === 'HOJA') {
    const dOut = await m.disease.run({ pixel_values: toTensor(centerCrop(canvas, 256, 224), [0.5, 0.5, 0.5], [0.5, 0.5, 0.5]) });
    const dp = softmax(dOut.logits.data as Float32Array);
    diseaseTop3 = topK(dp, 3).map((i) => ({ index: i, prob: r3(dp[i]) }));
    disease = diseaseTop3[0];
  }
  return { slot, organs, clef, clefKb, topFamily: { family: tf, prob: r3(tp) }, clip, disease, diseaseTop3 };
}

/** Analiza todas las fotos con los modelos y devuelve los hallazgos visuales (sin interpretar). */
export async function analyzePhotos(photos: { slot: number; canvas: HTMLCanvasElement }[], progress?: Progress): Promise<VisualFindings> {
  const m = await loadModels(progress);
  const out: PhotoVision[] = [];
  for (const [i, p] of photos.entries()) {
    progress?.(`Analizando la fotografía ${p.slot} con los modelos de reconocimiento`, (i + 0.5) / photos.length);
    await new Promise((r) => setTimeout(r, 0));
    out.push(await analyzePhoto(m, p.slot, p.canvas));
  }
  return {
    photos: out, diseaseModelAvailable: !!m.disease, kbInClef: [...m.kbIndex.keys()],
    models: [MODEL_FILES.clef.name, MODEL_FILES.clip.name, ...(m.disease ? [MODEL_FILES.disease.name] : [])],
  };
}

export const diseaseLabel = (i: number) => DISEASE_LABELS[i];
