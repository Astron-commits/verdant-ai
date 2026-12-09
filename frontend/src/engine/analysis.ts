// Motor de análisis automático: interpreta lo que los modelos de visión ven en las fotos (vision.ts) y el análisis
// de color (imageFeatures.ts), y lo contrasta con la base de conocimiento botánica (especies, enfermedades, plagas,
// tratamientos, prevención y fuentes). El usuario solo aporta las fotografías. Determinista: mismos hallazgos,
// mismo resultado. Nunca da una identificación por confirmada: el máximo es «probable».
import type {
  AnalysisResult, Candidate, Cause, CompleteReport, Differential, Health, HealthCode, IdentificationStatus,
  ImageFeatures, QuickReport, SourceRef, SourceStatus, PhotoVision, Symptom, VisualFindings,
} from '../types';
import { DISEASE_LABELS, type DiseaseLabel } from './diseaseLabels';
import {
  PROBLEMS, PROBLEM_TYPES, SPECIES, parseType, searchLink, symptomItem,
  type ProblemInfo, type ProblemTypeCode, type SourceInfo, type SpeciesInfo,
} from './kb';
import { normalize, stems } from './text';

// ------------------------------------------------------------------ umbrales (documentados en el README)

/** Probabilidad mínima de que una foto muestre una planta (suma de hoja, flor, fruto, planta, árbol y jardín). */
export const PLANT_PHOTO_MIN = 0.35;
/** Puntuación de especie para «probable» y para «incierta». */
export const PROBABLE_MIN = 0.55;
export const UNCERTAIN_MIN = 0.25;
/** Confianza mínima del modelo de hojas para tener en cuenta su resultado. */
export const DISEASE_MIN = 0.8;
/** Si Pl@ntNet atribuye al menos esta masa a otra familia, el resultado del modelo de hojas se descarta. */
export const FAMILY_CONTRADICTION = 0.5;
/** Probabilidad de Pl@ntNet a partir de la cual una foto muestra «con seguridad» una especie. */
export const CLEF_CONFIDENT = 0.5;

export const INSUFFICIENT_MESSAGE = 'Las fotografías no permiten identificar con suficiente precisión la especie o evaluar '
  + 'completamente su estado de salud. Intenta subir una imagen más clara o una fotografía desde otro ángulo.';

const PLANT_ORGANS = new Set(['HOJA', 'FLOR', 'FRUTO', 'PLANTA', 'ARBOL', 'JARDIN']);
const ORGAN_ES: Record<string, string> = {
  HOJA: 'hojas de cerca', FLOR: 'flor', FRUTO: 'fruto', PLANTA: 'planta completa', ARBOL: 'árbol', JARDIN: 'jardín',
  PERSONA: 'persona', EDIFICIO: 'edificio', ANIMAL: 'animal', OBJETO: 'objeto', BORROSA: 'imagen borrosa u oscura',
};

const STATUS_LABEL: Record<IdentificationStatus, string> = {
  CONFIRMADA: 'Identificación confirmada',
  PROBABLE: 'Identificación probable',
  INCIERTA: 'Identificación incierta',
  INSUFICIENTE: 'Información insuficiente para identificar',
};

const pct = (x: number) => `${Math.round(x * 100)} %`;
const lower = (s: string) => (s ? s.charAt(0).toLowerCase() + s.slice(1) : s);
const binomial = (s: string) => s.replace(/\s+/g, ' ').replace('× ', '×').split(' ').slice(0, 2).join(' ').replace('×', '× ');
const speciesByName = (sci: string | null) => (sci ? SPECIES.find((s) => s.scientificName === sci) ?? null : null);

export function firstSentence(t: string | null | undefined): string | null {
  if (!t || !t.trim()) return null;
  const i = t.indexOf('. ');
  return i > 0 ? t.slice(0, i + 1) : t.trim();
}
function sentences(t: string | null | undefined, max: number): string[] {
  if (!t) return [];
  return t.split(/(?<=\.)\s+/).map((s) => s.trim()).filter(Boolean).slice(0, max);
}
export function searchTerm(agent: string | null, fallback: string): string {
  if (!agent || !agent.trim()) return fallback;
  const t = agent.replace(/\(.*?\)/g, '').split(/[,;]/)[0].trim();
  return t || fallback;
}
function bestLink(sources: SourceInfo[], term: string): string | null {
  const withTemplate = sources.find((s) => s.searchUrlTemplate);
  if (withTemplate) return searchLink(withTemplate, term);
  return sources[0]?.url ?? null;
}
const problemByName = (prefix: string | null) => (prefix ? PROBLEMS.find((p) => p.name.startsWith(prefix)) ?? null : null);

// ------------------------------------------------------------------ fotos con planta

export interface PhotoCheck { slot: number; plantProb: number; organ: string; organProb: number; isPlant: boolean }

export function checkPhotos(v: VisualFindings): PhotoCheck[] {
  return v.photos.map((p) => {
    const plantProb = p.organs.filter((o) => PLANT_ORGANS.has(o.code)).reduce((a, o) => a + o.prob, 0);
    return { slot: p.slot, plantProb, organ: p.organs[0]?.code ?? 'OBJETO', organProb: p.organs[0]?.prob ?? 0, isPlant: plantProb >= PLANT_PHOTO_MIN };
  });
}

// ------------------------------------------------------------------ identificación

export interface AutoCandidate {
  kb: SpeciesInfo | null; scientificName: string; commonName: string; family: string; genus: string;
  score: number; source: string; evidence: string[];
}
export interface AutoIdentification { status: IdentificationStatus; explanation: string; candidates: AutoCandidate[] }

const mean = (xs: number[]) => (xs.length ? xs.reduce((a, b) => a + b, 0) / xs.length : 0);

export function identify(v: VisualFindings, checks: PhotoCheck[]): AutoIdentification {
  const plantPhotos = v.photos.filter((p) => checks.find((c) => c.slot === p.slot)?.isPlant);
  if (plantPhotos.length === 0) {
    const seen = checks.map((c) => `foto ${c.slot}: ${ORGAN_ES[c.organ] ?? c.organ}`).join('; ');
    return { status: 'INSUFICIENTE', candidates: [],
      explanation: `No se reconoce una planta en las fotografías (${seen}). ${INSUFFICIENT_MESSAGE}` };
  }
  const n = plantPhotos.length;
  const inClef = new Set(v.kbInClef);
  const scores = new Map<string, { score: number; evidence: string[]; sources: Set<string> }>();
  const add = (kb: string, value: number, source: string, evidence: string) => {
    const e = scores.get(kb) ?? { score: 0, evidence: [], sources: new Set<string>() };
    if (value > e.score) e.score = value;
    if (value >= 0.1) { e.evidence.push(evidence); e.sources.add(source); }
    scores.set(kb, e);
  };
  // Pl@ntNet (especies de la base local que cubre)
  // Una foto en la que Pl@ntNet está seguro basta, salvo que otra foto muestre con seguridad otra especie
  // (entonces se promedia y la identificación baja a incierta).
  const topClef = (p: PhotoVision) => p.clef[0] ?? null;
  const contradicts = (bestSlot: number, same: (p: PhotoVision) => boolean) => plantPhotos.some((p) =>
    p.slot !== bestSlot && (topClef(p)?.prob ?? 0) >= CLEF_CONFIDENT && !same(p));
  for (const kb of inClef) {
    const per = plantPhotos.map((p) => p.clefKb[kb] ?? 0);
    const best = Math.max(...per);
    const slot = plantPhotos[per.indexOf(best)].slot;
    const m = contradicts(slot, (p) => (p.clefKb[kb] ?? 0) >= CLEF_CONFIDENT) ? mean(per) : best;
    add(kb, m, 'Pl@ntNet', `Pl@ntNet (PlantCLEF 2024) asigna ${pct(best)} a esta especie en la foto ${slot}`);
  }
  // MobileCLIP (especies de la base local que Pl@ntNet no cubre)
  for (const s of SPECIES) {
    if (inClef.has(s.scientificName)) continue;
    const per = plantPhotos.map((p) => p.clip.find((c) => c.kb === s.scientificName)?.prob ?? 0);
    const best = Math.max(...per);
    if (best <= 0) continue;
    const slot = plantPhotos[per.indexOf(best)].slot;
    add(s.scientificName, mean(per) * 0.85, 'MobileCLIP', `MobileCLIP encuentra la foto ${slot} parecida a «${s.commonName.toLowerCase()}» (${pct(best)})`);
  }
  // Modelo de hojas: el cultivo que reconoce también es una pista de especie
  for (const p of plantPhotos) {
    if (!p.disease || p.disease.prob < DISEASE_MIN) continue;
    const lbl = DISEASE_LABELS[p.disease.index];
    if (!lbl?.kbSpecies) continue;
    const contradicted = !!p.topFamily && p.topFamily.prob >= FAMILY_CONTRADICTION && p.topFamily.family !== lbl.family;
    if (contradicted) continue;
    add(lbl.kbSpecies, (p.disease.prob * 0.7) / n, 'Modelo de hojas',
      `El modelo de hojas reconoce una hoja de ${lbl.cropEs.toLowerCase()} en la foto ${p.slot} (${pct(p.disease.prob)})`);
  }
  // Varias fuentes de acuerdo refuerzan la puntuación
  const kbCands: AutoCandidate[] = [];
  scores.forEach((e, kb) => {
    const s = speciesByName(kb);
    if (!s || e.score < 0.1) return;
    const bonus = e.sources.size > 1 ? 0.1 : 0;
    kbCands.push({ kb: s, scientificName: s.scientificName, commonName: s.commonName, family: s.family, genus: s.genus,
      score: Math.min(0.99, e.score + bonus), source: [...e.sources].join(' + '), evidence: e.evidence });
  });
  kbCands.sort((a, b) => b.score - a.score);
  // Mejor especie de Pl@ntNet que no está en la base local
  const ext = new Map<string, { sum: number; best: number; slot: number; genus: string; family: string }>();
  for (const p of plantPhotos) for (const c of p.clef) {
    const e = ext.get(c.species) ?? { sum: 0, best: 0, slot: p.slot, genus: c.genus, family: c.family };
    e.sum += c.prob;
    if (c.prob > e.best) { e.best = c.prob; e.slot = p.slot; }
    ext.set(c.species, e);
  }
  const extCands: AutoCandidate[] = [...ext.entries()]
    .filter(([sp]) => !SPECIES.some((s) => s.scientificName === binomial(sp) || (s.scientificName.endsWith('spp.') && s.genus === sp.split(' ')[0])))
    .map(([sp, e]) => ({ kb: null, scientificName: binomial(sp), commonName: binomial(sp), family: e.family, genus: e.genus,
      score: contradicts(e.slot, (p) => topClef(p)?.species === sp) ? e.sum / n : e.best, source: 'Pl@ntNet', evidence: [`Pl@ntNet (PlantCLEF 2024) asigna ${pct(e.best)} a ${sp} en la foto ${e.slot}`] }))
    .sort((a, b) => b.score - a.score);

  const topKb = kbCands[0];
  const topExt = extCands[0];
  const describe = (c: AutoCandidate) => c.kb ? `${c.commonName} (${c.scientificName})` : `${c.scientificName} (familia ${c.family})`;
  if (topKb && topKb.score >= PROBABLE_MIN && (!topExt || topKb.score >= topExt.score)) {
    return { status: 'PROBABLE', candidates: [topKb, ...kbCands.slice(1, 3).filter((c) => c.score >= UNCERTAIN_MIN / 2)],
      explanation: `${describe(topKb)} es la especie más compatible con las fotos (${pct(topKb.score)}). ${topKb.evidence.join('; ')}. `
        + 'Es una identificación automática: compárala con la ficha botánica antes de darla por segura.' };
  }
  if (topExt && topExt.score >= PROBABLE_MIN && (!topKb || topExt.score > topKb.score)) {
    return { status: 'PROBABLE', candidates: [topExt, ...kbCands.slice(0, 2).filter((c) => c.score >= UNCERTAIN_MIN)],
      explanation: `${describe(topExt)} es la especie más compatible con las fotos (${pct(topExt.score)}). ${topExt.evidence[0]}. `
        + 'Esta especie no está en la base local de VERDANT, así que no hay ficha de enfermedades ni cuidados específicos.' };
  }
  const pool = [...kbCands, ...extCands].filter((c) => c.score >= UNCERTAIN_MIN).sort((a, b) => b.score - a.score).slice(0, 3);
  if (pool.length) {
    return { status: 'INCIERTA', candidates: pool,
      explanation: `Las fotos son compatibles con varias especies y ninguna destaca lo suficiente: ${pool.map((c) => `${describe(c)} ${pct(c.score)}`).join('; ')}. `
        + 'Una foto más nítida de las hojas o de la flor ayudaría a distinguirlas.' };
  }
  return { status: 'INSUFICIENTE', candidates: [], explanation: INSUFFICIENT_MESSAGE };
}

// ------------------------------------------------------------------ enfermedades y signos

export interface DetectedDisease { slot: number; label: DiseaseLabel; prob: number; problem: ProblemInfo | null }
export interface ProblemMatch {
  problem: ProblemInfo; score: number; matchedTerms: string[]; linked: boolean;
  origin: 'MODELO' | 'COLOR'; prob: number | null; slots: number[];
}

/** Resultados del modelo de hojas que superan los filtros de confianza y de coherencia con la especie. */
export function acceptedDiseases(v: VisualFindings, id: AutoIdentification): { detected: DetectedDisease[]; rejected: string[] } {
  const detected: DetectedDisease[] = [];
  const rejected: string[] = [];
  const top = id.status === 'PROBABLE' ? id.candidates[0] : null;
  for (const p of v.photos) {
    if (!p.disease) continue;
    const lbl = DISEASE_LABELS[p.disease.index];
    if (!lbl) continue;
    if (p.disease.prob < DISEASE_MIN) { rejected.push(`foto ${p.slot}: el modelo de hojas no está seguro (${pct(p.disease.prob)})`); continue; }
    if (p.topFamily && p.topFamily.prob >= FAMILY_CONTRADICTION && p.topFamily.family !== lbl.family) {
      rejected.push(`foto ${p.slot}: el modelo de hojas sugiere ${lbl.cropEs.toLowerCase()}, pero Pl@ntNet ve otra familia (${p.topFamily.family})`);
      continue;
    }
    if (top && top.family !== lbl.family) {
      rejected.push(`foto ${p.slot}: el modelo de hojas sugiere ${lbl.cropEs.toLowerCase()}, que no coincide con la especie identificada`);
      continue;
    }
    detected.push({ slot: p.slot, label: lbl, prob: p.disease.prob, problem: problemByName(lbl.kbProblem) });
  }
  return { detected, rejected };
}

/** Busca en la base local los problemas cuyos síntomas coinciden con los signos de color detectados. */
export function matchColorSigns(images: ImageFeatures[], hostIds: Set<number>, genera: Set<string>): ProblemMatch[] {
  const codes = [...new Set(images.flatMap((f) => f.indicators.flatMap((i) => i.relatedSymptoms)))];
  if (codes.length === 0) return [];
  const observed = new Set<string>();
  for (const c of codes) for (const t of symptomItem(c)?.terms ?? []) stems(t).forEach((x) => observed.add(x));
  const slots = images.filter((f) => f.indicators.length).map((f) => f.slot);
  const out: ProblemMatch[] = [];
  for (const p of PROBLEMS) {
    const matchedTerms: string[] = [];
    for (const k of (p.keywords ?? '').split(',')) {
      const ks = stems(k);
      if (ks.size > 0 && [...ks].every((x) => observed.has(x))) matchedTerms.push(k.trim());
    }
    if (matchedTerms.length < 2) continue;
    const linked = [...p.speciesIds].some((sid) => hostIds.has(sid))
      || (!!p.hostsNote && [...genera].some((g) => normalize(p.hostsNote).includes(g)));
    if (hostIds.size > 0 && p.speciesIds.size > 0 && !linked) continue;
    out.push({ problem: p, score: matchedTerms.length * 2 + (linked ? 2.5 : 0), matchedTerms, linked, origin: 'COLOR', prob: null, slots });
  }
  return out.sort((a, b) => b.score - a.score).slice(0, 2);
}

// ------------------------------------------------------------------ evaluación completa

export interface Evaluation {
  images: ImageFeatures[]; vision: VisualFindings; checks: PhotoCheck[]; id: AutoIdentification;
  kbSpecies: SpeciesInfo | null; detected: DetectedDisease[]; rejected: string[]; healthyLeaf: DetectedDisease | null;
  problems: ProblemMatch[]; extraCauses: DetectedDisease[];
}

export function evaluate(images: ImageFeatures[], vision: VisualFindings): Evaluation {
  const checks = checkPhotos(vision);
  const id = identify(vision, checks);
  const kbSpecies = id.status === 'PROBABLE' ? id.candidates[0]?.kb ?? null : null;
  const { detected, rejected } = acceptedDiseases(vision, id);
  const sick = detected.filter((d) => !d.label.healthy).sort((a, b) => b.prob - a.prob);
  const healthyLeaf = detected.filter((d) => d.label.healthy).sort((a, b) => b.prob - a.prob)[0] ?? null;
  const problems: ProblemMatch[] = [];
  const extraCauses: DetectedDisease[] = [];
  const seen = new Set<string>();
  for (const d of sick) {
    const key = d.problem?.id ?? d.label.name;
    if (seen.has(key)) continue;
    seen.add(key);
    if (d.problem) {
      const linked = kbSpecies ? d.problem.speciesIds.has(kbSpecies.id) : true;
      problems.push({ problem: d.problem, score: 10 + d.prob * 10, matchedTerms: [], linked, origin: 'MODELO', prob: d.prob, slots: [d.slot] });
    } else {
      extraCauses.push(d);
    }
  }
  const hostIds = new Set<number>();
  const genera = new Set<string>();
  const hostCands = id.status === 'PROBABLE' ? id.candidates.slice(0, 1) : id.candidates;
  for (const c of hostCands) { if (c.kb) hostIds.add(c.kb.id); genera.add(normalize(c.genus)); }
  for (const m of matchColorSigns(images, hostIds, genera)) if (!problems.some((x) => x.problem.id === m.problem.id)) problems.push(m);
  return { images, vision, checks, id, kbSpecies, detected, rejected, healthyLeaf, problems, extraCauses };
}

// ------------------------------------------------------------------ resultado (PLANTEAR)

const HEALTH_LABEL: Record<HealthCode, string> = {
  BUENA: 'Salud aparentemente buena',
  ESTRES: 'Posibles señales de estrés',
  ATENCION: 'Síntomas que requieren atención',
  INDETERMINADO: 'Estado indeterminado por falta de información',
};
const health = (s: HealthCode, rationale: string, confidence: number | null = null): Health =>
  ({ status: s, label: HEALTH_LABEL[s], rationale, confidence });

export const METHOD: Record<string, string> = {
  especie: 'Pl@ntNet (PlantCLEF 2024, 7 806 especies) y MobileCLIP, ejecutados en tu navegador',
  enfermedades: 'Modelo de hojas PlantVillage (38 enfermedades o estados sanos de 14 cultivos), solo en fotos de hojas',
  color: 'Medición de color, luz y nitidez de cada foto',
  conocimiento: 'Base de conocimiento botánica VERDANT: fichas de especies, enfermedades, plagas, tratamientos y fuentes',
};

function colorText(images: ImageFeatures[]): string {
  const list = [...new Set(images.flatMap((f) => f.indicators.map((i) => i.label.toLowerCase())))];
  return list.length ? ` El análisis de color también detectó: ${list.join('; ')}.` : '';
}

function healthOf(ev: Evaluation): Health {
  const sick = ev.detected.filter((d) => !d.label.healthy);
  const color = colorText(ev.images);
  if (sick.length) {
    const d = sick.sort((a, b) => b.prob - a.prob)[0];
    return health('ATENCION', `El modelo de hojas reconoce un patrón de ${lower(d.label.name)} en la foto ${d.slot} (${pct(d.prob)}). `
      + 'Es un problema transmisible: conviene actuar pronto y confirmarlo.' + color, d.prob);
  }
  const hasColor = ev.images.some((f) => f.indicators.length);
  if (hasColor) {
    return health('ESTRES', 'Las fotos muestran cambios de color que pueden indicar estrés o el comienzo de un problema.'
      + color + ' No bastan para un diagnóstico.', null);
  }
  if (ev.healthyLeaf) {
    return health('BUENA', `El modelo de hojas considera sana la hoja de la foto ${ev.healthyLeaf.slot} (${pct(ev.healthyLeaf.prob)}) `
      + 'y no se detectaron manchas ni cambios de color.', ev.healthyLeaf.prob);
  }
  const unsure = ev.rejected.length ? ` Resultados descartados por poca seguridad: ${ev.rejected.join('; ')}.` : '';
  if (ev.checks.some((c) => c.isPlant) && ev.id.status === 'PROBABLE' && !ev.rejected.length) {
    const leaf = ev.checks.some((c) => c.organ === 'HOJA');
    return health('BUENA', 'No se detectaron manchas, amarilleo ni zonas secas en las fotos.'
      + (leaf ? '' : ' Sin una foto cercana de las hojas la revisión es más limitada.'), null);
  }
  if (ev.checks.some((c) => c.isPlant)) {
    const lead = ev.id.status === 'PROBABLE'
      ? 'La especie se identificó, pero el estado de las hojas no se pudo evaluar con seguridad, así que no es posible '
      : 'Los modelos no reconocen con seguridad la planta ni el estado de sus hojas, así que no es posible ';
    return health('INDETERMINADO', `${lead}afirmar si está sana o enferma.${unsure} ${INSUFFICIENT_MESSAGE}`);
  }
  return health('INDETERMINADO', 'No se reconoce una planta en las fotos, así que no es posible evaluar su salud.');
}

function symptomsOf(ev: Evaluation): Symptom[] {
  const out: Symptom[] = [];
  for (const d of ev.detected.filter((x) => !x.label.healthy)) {
    const t: ProblemTypeCode = d.problem ? d.problem.type : d.label.name.toLowerCase().includes('virus') ? 'VIRUS'
      : d.label.name.toLowerCase().includes('bacteria') ? 'BACTERIA' : d.label.name.toLowerCase().includes('araña') ? 'PLAGA' : 'HONGO';
    out.push({ description: `Patrón de ${lower(d.label.name)} en la hoja (confianza ${pct(d.prob)})`, location: `Foto ${d.slot}`,
      category: t, categoryLabel: 'Detectado por el modelo de hojas', severity: null, origin: 'DETECTADO_MODELO' });
  }
  for (const f of ev.images) for (const ind of f.indicators) {
    out.push({ description: `${ind.label}. ${ind.detail}`, location: `Foto ${f.slot}`, category: 'DESCONOCIDO',
      categoryLabel: 'Medido en el color de la foto', severity: null, origin: 'INDICIO_IMAGEN' });
  }
  return out;
}

function toConfirm(p: ProblemInfo): string | null {
  const kws = (p.keywords ?? '').split(',').map((k) => k.trim()).filter(Boolean).slice(0, 4);
  return kws.length ? `Para confirmarlo, revisa si la planta muestra: ${kws.join(', ')}.` : null;
}

function causes(ev: Evaluation): Cause[] {
  const out: Cause[] = [];
  for (const m of ev.problems) {
    const p = m.problem;
    if (m.origin === 'MODELO') {
      const host = ev.kbSpecies ? (m.linked ? ` ${ev.kbSpecies.commonName} figura como hospedante en la ficha.` : ' La especie identificada no figura entre sus hospedantes registrados.') : '';
      out.push({ name: p.name, type: p.type, typeLabel: PROBLEM_TYPES[p.type].label, causalAgent: p.causalAgent,
        likelihood: (m.prob ?? 0) >= 0.9 ? 'ALTA' : 'MEDIA', status: 'SOSPECHADA',
        evidence: `El modelo de hojas reconoce este patrón en la foto ${m.slots.join(', ')} (${pct(m.prob ?? 0)}). `
          + `Síntomas descritos en la ficha: ${firstSentence(p.symptoms) ?? '—'}${host}`,
        knowledgeId: p.id, toConfirm: toConfirm(p) });
    } else {
      out.push({ name: p.name, type: p.type, typeLabel: PROBLEM_TYPES[p.type].label, causalAgent: p.causalAgent,
        likelihood: m.score >= 8 ? 'MEDIA' : 'BAJA', status: 'HIPOTESIS',
        evidence: `El análisis de color de la foto ${m.slots.join(', ')} muestra signos que la ficha asocia a este problema: ${m.matchedTerms.join(', ')}.`
          + (m.linked ? ' La especie identificada figura como hospedante.' : ''),
        knowledgeId: p.id, toConfirm: toConfirm(p) });
    }
  }
  for (const d of ev.extraCauses) {
    const t: ProblemTypeCode = d.label.name.toLowerCase().includes('bacteria') ? 'BACTERIA' : d.label.name.toLowerCase().includes('hlb') ? 'BACTERIA' : 'HONGO';
    out.push({ name: d.label.name, type: t, typeLabel: PROBLEM_TYPES[t].label, causalAgent: null,
      likelihood: d.prob >= 0.9 ? 'ALTA' : 'MEDIA', status: 'SOSPECHADA',
      evidence: `El modelo de hojas reconoce este patrón en la foto ${d.slot} (${pct(d.prob)}). La base local aún no tiene una ficha de este problema.`,
      knowledgeId: null, toConfirm: 'Consulta a un técnico agrícola o un laboratorio de sanidad vegetal para confirmarlo.' });
  }
  return out.sort((a, b) => (a.status === b.status ? 0 : a.status === 'SOSPECHADA' ? -1 : 1)).slice(0, 4);
}

const problemById = (id: string | null) => (id ? PROBLEMS.find((p) => p.id === id) ?? null : null);

function mainRecommendation(ev: Evaluation, cs: Cause[], h: Health): string {
  if (cs.length) {
    const top = cs[0];
    const p = problemById(top.knowledgeId);
    const t = firstSentence(p?.treatment);
    if (top.status === 'SOSPECHADA') return `Se sospecha ${lower(top.name)}. ${t ?? 'Retira las hojas afectadas y consulta a un especialista.'}`;
    return `Vigila la evolución de la planta: los signos de color podrían deberse a ${lower(top.name)}. ${top.toConfirm ?? ''}`.trim();
  }
  if (ev.id.status === 'INSUFICIENTE' || h.status === 'INDETERMINADO') return INSUFFICIENT_MESSAGE;
  if (h.status === 'ESTRES') return 'Revisa el riego, la luz y el drenaje: los cambios de color suelen empezar por ahí. Vuelve a fotografiar la planta en unos días.';
  const care = firstSentence(ev.kbSpecies?.growingConditions);
  return 'La planta no muestra problemas visibles: mantén sus cuidados habituales y revísala cada semana.' + (care ? ` Cuidados recomendados: ${care}` : '');
}

function recommendations(ev: Evaluation, cs: Cause[]): string[] {
  const out: string[] = [];
  const p = problemById(cs[0]?.knowledgeId ?? null);
  if (p) {
    for (const s of sentences(p.treatment, 2)) out.push(`Manejo (${p.name}): ${s}`);
    const prev = firstSentence(p.prevention);
    if (prev) out.push(`Prevención: ${prev}`);
    if (['HONGO', 'BACTERIA', 'VIRUS', 'PLAGA'].includes(p.type)) out.push('Aísla la planta de otras cercanas y retira las partes muy dañadas.');
  } else if (cs.length) {
    out.push('Retira las hojas afectadas, evita mojar el follaje al regar y mejora la ventilación.');
  }
  const s = ev.kbSpecies;
  if (s?.growingConditions && out.length < 5) out.push(`Cuidados de ${lower(s.commonName)}: ${firstSentence(s.growingConditions)}`);
  if (!s && ev.id.status === 'PROBABLE') out.push(`Consulta la ficha de ${ev.id.candidates[0].scientificName} en GBIF o POWO para conocer sus cuidados.`);
  if (out.length === 0) out.push('Revisa la planta cada semana, incluido el envés de las hojas.');
  return out.slice(0, 5);
}

/** Sugerencias opcionales para mejorar el análisis: siempre sobre las fotos, nunca preguntas sobre síntomas. */
function photoSuggestions(ev: Evaluation): string[] {
  const out: string[] = [];
  for (const f of ev.images) if (f.qualityIssues.length) out.push(`Foto ${f.slot}: ${f.qualityIssues.join(' ').toLowerCase()}`);
  for (const c of ev.checks) if (!c.isPlant) out.push(`En la foto ${c.slot} no se reconoce una planta (parece: ${ORGAN_ES[c.organ] ?? c.organ}).`);
  if (ev.id.status === 'INCIERTA' || ev.id.status === 'INSUFICIENTE') out.push('Opcional: una foto más nítida de la flor o de las hojas, o desde otro ángulo, puede mejorar la identificación.');
  if (!ev.checks.some((c) => c.organ === 'HOJA')) out.push('Opcional: una foto cercana de una hoja permite revisar enfermedades con el modelo de hojas.');
  return out;
}

function knowledgeNotices(ev: Evaluation): string[] {
  const out: string[] = [];
  if (ev.kbSpecies && !ev.kbSpecies.taxonomyVerified) out.push(`La taxonomía de la ficha de ${ev.kbSpecies.scientificName} aún no se ha verificado con GBIF.`);
  if (!ev.vision.diseaseModelAvailable) out.push('El modelo de enfermedades de hoja no se pudo cargar; la salud se evaluó solo con el análisis de color.');
  if (ev.rejected.length) out.push(`Resultados del modelo de hojas descartados por baja confianza o incoherencia: ${ev.rejected.join('; ')}.`);
  out.push('Los modelos de reconocimiento pueden equivocarse. Los resultados son orientativos y no sustituyen la revisión de un especialista.');
  return out;
}

function modelSources(ev: Evaluation): SourceRef[] {
  const refs: SourceRef[] = [
    { name: 'Pl@ntNet — modelo MobileNetV4 entrenado con PlantCLEF 2024 (Apache 2.0)', url: 'https://huggingface.co/PlantNet/mobilenetv4-conv-s-plantclef2024', kind: 'MODELO', note: 'Identificación de especie' },
    { name: 'MobileCLIP-S0 (Apple)', url: 'https://huggingface.co/Xenova/mobileclip_s0', kind: 'MODELO', note: 'Tipo de foto y especies no cubiertas por Pl@ntNet' },
  ];
  if (ev.vision.diseaseModelAvailable) {
    refs.push({ name: 'Modelo de enfermedades de hoja entrenado con PlantVillage (Hughes y Salathé, 2015)', url: 'https://huggingface.co/onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX', kind: 'MODELO', note: 'Enfermedades de hoja' });
  }
  return refs;
}

function localSources(ev: Evaluation): SourceRef[] {
  const refs: SourceRef[] = [];
  const seen = new Set<string>();
  const add = (r: SourceRef) => { if (r.url && !seen.has(r.url)) { seen.add(r.url); refs.push(r); } };
  const s = ev.kbSpecies;
  if (s) s.sources.forEach((src) => add({ name: src.name, url: searchLink(src, s.scientificName.replace(' spp.', '')), kind: 'BASE_LOCAL', note: `Ficha de ${s.scientificName}` }));
  for (const m of ev.problems.slice(0, 4)) {
    const term = searchTerm(m.problem.causalAgent, m.problem.name);
    m.problem.sources.forEach((src) => add({ name: src.name, url: searchLink(src, term), kind: 'BASE_LOCAL', note: `Ficha: ${m.problem.name}` }));
  }
  return [...refs.slice(0, 8), ...modelSources(ev)];
}

function candidatesOf(id: AutoIdentification): Candidate[] {
  return id.candidates.map((c) => ({
    commonName: c.commonName, scientificName: c.scientificName, family: c.family, genus: c.genus,
    confidence: Math.round(c.score * 100) / 100, keyFeatures: c.evidence, conflicts: [], inKnowledgeBase: !!c.kb,
    speciesId: c.kb?.id ?? null, declared: false, source: c.source,
  }));
}

export function initial(analysisId: string, ev: Evaluation): AnalysisResult {
  const images = ev.images;
  const createdAt = new Date().toISOString();
  if (!images.some((f) => f.usable) || ev.checks.every((c) => !c.isPlant)) {
    return { analysisId, createdAt, status: 'NEEDS_MORE_PHOTOS', message: INSUFFICIENT_MESSAGE,
      identification: null, health: health('INDETERMINADO', ev.id.explanation), symptoms: [], causes: [],
      mainRecommendation: 'Sube una fotografía nítida de la planta con buena luz natural y vuelve a pulsar PLANTEAR.',
      recommendations: [], additionalInfoNeeded: [], requestedPhotos: photoSuggestions(ev), sources: modelSources(ev),
      notices: [], imageAnalysis: images, suggestedChecks: [], method: METHOD };
  }
  const id = ev.id;
  const candidates = candidatesOf(id);
  const best = candidates[0];
  const s = ev.kbSpecies;
  const headline = !best ? 'Especie no identificada' : id.status === 'PROBABLE'
    ? `Probablemente ${best.inKnowledgeBase ? `${best.commonName} (${best.scientificName})` : best.scientificName}` : 'Varias especies posibles';
  const h = healthOf(ev);
  const cs = causes(ev);
  const organs = ev.checks.filter((c) => c.isPlant).map((c) => `foto ${c.slot}: ${ORGAN_ES[c.organ]}`).join('; ');
  const message = id.status === 'PROBABLE' ? 'Análisis automático completado.'
    : id.status === 'INCIERTA' ? 'Análisis automático completado. La especie no se pudo determinar con seguridad.'
      : INSUFFICIENT_MESSAGE;
  return {
    analysisId, createdAt, status: 'COMPLETED', message,
    identification: {
      status: id.status, statusLabel: STATUS_LABEL[id.status], explanation: id.explanation,
      ambiguous: id.status !== 'PROBABLE', headline, candidates,
      distinguishingFeatures: best ? `Lo que muestran las fotos: ${organs}. ${best.keyFeatures.join('. ')}.` : null,
      details: {
        description: s?.description ?? null, morphology: s?.morphology ?? null, leaves: s?.leaves ?? null,
        flowersFruits: s?.flowersFruits ?? null, distribution: s?.distribution ?? null, growingConditions: s?.growingConditions ?? null,
        observedLeaves: null, observedFlowersFruits: null, observedHabit: organs || null, taxonomyVerified: !!s?.taxonomyVerified,
      },
    },
    health: h, symptoms: symptomsOf(ev), causes: cs, mainRecommendation: mainRecommendation(ev, cs, h),
    recommendations: recommendations(ev, cs), additionalInfoNeeded: [], requestedPhotos: photoSuggestions(ev),
    sources: localSources(ev), notices: knowledgeNotices(ev), imageAnalysis: images, suggestedChecks: [], method: METHOD,
  };
}

// ------------------------------------------------------------------ informes

export function identificationLine(r: AnalysisResult): string {
  const id = r.identification!;
  const best = id.candidates[0];
  if (!best) return 'Especie no identificada (información insuficiente)';
  const name = best.inKnowledgeBase ? `${best.commonName} (${best.scientificName})` : `${best.scientificName} (no registrada en la base local)`;
  if (id.status === 'PROBABLE') return `Probablemente ${name}`;
  return 'Incierta. Posibles: ' + id.candidates.map((c) => (c.inKnowledgeBase ? `${c.commonName} (${c.scientificName})` : c.scientificName)).join(', ');
}

const REPORT_METHOD = 'Análisis automático de las fotos (Pl@ntNet, MobileCLIP, modelo de hojas PlantVillage y color) contrastado con la base de conocimiento VERDANT';

export function quick(r: AnalysisResult): QuickReport {
  const id = r.identification!;
  let summary = `${id.statusLabel}. ${r.health.label}: ${r.health.rationale}`;
  if (r.causes.length) summary += (r.causes[0].status === 'SOSPECHADA' ? ' Problema sospechado: ' : ' Posible causa a vigilar: ') + r.causes[0].name + '.';
  return {
    analysisId: r.analysisId, generatedAt: new Date().toISOString(), identification: identificationLine(r),
    scientificName: id.candidates[0]?.scientificName ?? null, health: r.health, summary,
    symptoms: r.symptoms.map((s) => s.description),
    causes: r.causes.slice(0, 3), mainRecommendation: r.mainRecommendation, sources: r.sources, notices: r.notices,
    identificationStatus: id.status, method: REPORT_METHOD,
  };
}

export interface Evidence { sourceCode: string; sourceName: string; title: string; url: string }

function suffix(sources: SourceInfo[]): string {
  return sources.length ? ` (referencias: ${sources.map((s) => s.code).join(', ')})` : '';
}

export function complete(r: AnalysisResult, ev: Evaluation, external: Evidence[], statuses: SourceStatus[], notices: string[]): CompleteReport {
  const s = ev.kbSpecies;
  const refs: { id: string; ref: SourceRef }[] = [];
  const byKnowledge = new Map<string, string>();
  let n = 1;
  if (s) refs.push({ id: 'S' + n++, ref: { name: `Base local VERDANT — ficha de ${s.scientificName}${suffix(s.sources)}`, url: bestLink(s.sources, s.scientificName.replace(' spp.', '')), kind: 'BASE_LOCAL', note: null } });
  for (const m of ev.problems) {
    const sid = 'S' + n++;
    byKnowledge.set(m.problem.id, sid);
    refs.push({ id: sid, ref: { name: `Base local VERDANT — ${m.problem.name}${suffix(m.problem.sources)}`, url: bestLink(m.problem.sources, searchTerm(m.problem.causalAgent, m.problem.name)), kind: 'BASE_LOCAL', note: null } });
  }
  for (const e of external) refs.push({ id: 'S' + n++, ref: { name: `${e.sourceName} — ${e.title.replace(/^[A-Z]+: /, '')}`, url: e.url, kind: 'API', note: 'Consultada en tiempo real durante este análisis' } });
  for (const m of modelSources(ev)) refs.push({ id: 'S' + n++, ref: m });
  const differential: Differential[] = r.causes.map((c) => {
    const sid = c.knowledgeId ? byKnowledge.get(c.knowledgeId) : undefined;
    const ref = refs.find((x) => x.id === sid);
    return { name: c.name, type: c.type, typeLabel: c.typeLabel, causalAgent: c.causalAgent, likelihood: c.likelihood, status: c.status,
      evidenceFor: c.evidence, evidenceAgainst: c.toConfirm, citations: ref ? [`[${ref.id}] ${ref.ref.name}`] : [] };
  });
  const treatments: string[] = [];
  const prevention: string[] = [];
  const top = problemById(r.causes[0]?.knowledgeId ?? null);
  if (top) {
    const suspected = r.causes[0].status === 'SOSPECHADA';
    for (const x of sentences(top.treatment, 4)) treatments.push(suspected ? x : `Si se confirma ${lower(top.name)}: ${x}`);
    prevention.push(...sentences(top.prevention, 3));
  }
  if (s?.growingConditions && prevention.length < 5) prevention.push(`Condiciones de cultivo de ${lower(s.commonName)}: ${firstSentence(s.growingConditions)}`);
  const summary = `${r.identification!.statusLabel}: ${identificationLine(r)}. Estado: ${r.health.label.toLowerCase()}. `
    + (differential.length === 0 ? (r.health.status === 'INDETERMINADO' ? 'Las fotos no permiten evaluar la salud con seguridad.' : 'No se detectaron enfermedades ni plagas en las fotos.')
      : (differential[0].status === 'SOSPECHADA' ? 'Problema sospechado: ' : 'Posible causa a vigilar: ') + differential[0].name + '.');
  const characteristics = s ? `${s.description ?? ''} ${s.morphology ?? ''} ${s.leaves ?? ''}`.trim().slice(0, 700)
    : r.identification!.candidates[0] ? `${r.identification!.candidates[0].scientificName}, familia ${r.identification!.candidates[0].family}. Especie sin ficha en la base local de VERDANT.` : null;
  return {
    analysisId: r.analysisId, generatedAt: new Date().toISOString(), identification: r.identification!, speciesCharacteristics: characteristics,
    health: r.health, symptoms: r.symptoms, executiveSummary: summary, differential,
    differentialNotes: differential.length ? 'Las enfermedades sospechadas proceden del modelo de hojas y las hipótesis, del análisis de color '
      + 'contrastado con las fichas de la base local. Ninguna se da por confirmada: la confirmación requiere examen presencial o de laboratorio.' : null,
    mainRecommendation: r.mainRecommendation, treatments: treatments.slice(0, 5), prevention: prevention.slice(0, 5),
    additionalInfoNeeded: r.requestedPhotos, bibliography: refs.map((x) => x.ref), externalSources: statuses, notices,
    method: REPORT_METHOD,
  };
}

/** Términos para la consulta a GBIF: especie identificada y agentes causales sospechados. */
export function externalTerms(ev: Evaluation): { plants: string[]; agents: string[] } {
  const plants = ev.id.candidates.slice(0, 2).map((c) => c.scientificName.replace(' spp.', ''));
  const agents = new Set<string>();
  for (const m of ev.problems.slice(0, 3)) {
    const a = m.problem.causalAgent;
    if (a && /^[A-Z][a-z]+ [a-z]+/.test(a) && !a.includes(',')) agents.add(a.split(/\s+/).slice(0, 2).join(' '));
  }
  return { plants, agents: [...agents] };
}

export { parseType };
