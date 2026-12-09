// Motor de análisis local (port de LocalAnalysisEngine, SpeciesKeyMatcher, KnowledgeRetrievalService
// y ResultAssembler del backend Java). Determinista: misma entrada, mismo resultado.
import type {
  AnalysisResult, Candidate, Cause, CatalogSymptom, CompleteReport, Differential, Health, HealthCode, IdentificationStatus,
  ImageFeatures, Observation, QuickReport, SourceRef, SourceStatus, Symptom,
} from '../types';
import {
  CATALOG, PROBLEMS, PROBLEM_TYPES, SPECIES, contextItem, locationItem, optionLabel, parseType, searchLink, symptomItem,
  traitLabel, type ProblemInfo, type ProblemTypeCode, type SourceInfo, type SpeciesInfo,
} from './kb';
import { normalize, stems } from './text';

// ------------------------------------------------------------------ observación

export function sanitize(o: Partial<Observation> | null | undefined): Observation {
  const traits: Record<string, string> = {};
  for (const [k, v] of Object.entries(o?.traits ?? {})) {
    const t = CATALOG.traits.find((x) => x.code === k);
    if (t && t.options.some((op) => op.code === v)) traits[k] = v;
  }
  const uniq = (l: string[] | undefined, ok: (c: string) => boolean, max: number) =>
    [...new Set((l ?? []).filter((c) => typeof c === 'string' && ok(c)))].slice(0, max);
  const symptoms = uniq(o?.symptoms, (c) => !!symptomItem(c), 25);
  const species = o?.declaredSpeciesId && SPECIES.some((s) => s.id === o.declaredSpeciesId) ? o.declaredSpeciesId : null;
  return {
    declaredSpeciesId: species,
    traits,
    symptoms,
    locations: uniq(o?.locations, (c) => !!locationItem(c), 10),
    context: uniq(o?.context, (c) => !!contextItem(c), 10),
    extent: o?.extent && CATALOG.extent.some((e) => e.code === o.extent) ? o.extent : null,
    noSymptoms: !!o?.noSymptoms && symptoms.length === 0,
  };
}

// ------------------------------------------------------------------ clave de identificación

const STATUS_LABEL: Record<IdentificationStatus, string> = {
  CONFIRMADA: 'Identificación confirmada por información suficiente',
  PROBABLE: 'Identificación probable',
  INCIERTA: 'Identificación incierta',
  INSUFICIENTE: 'Información insuficiente para identificar',
};

interface SpeciesScore {
  species: SpeciesInfo; matches: number; mismatches: number; unknown: number; matched: string[]; conflicts: string[];
  declared: boolean;
}
const net = (s: SpeciesScore) => s.matches - 1.5 * s.mismatches;
const compatibility = (s: SpeciesScore) => (s.matches + s.mismatches === 0 ? 0 : s.matches / (s.matches + s.mismatches));

interface KeyResult { status: IdentificationStatus; explanation: string; candidates: SpeciesScore[]; answered: number }

function score(s: SpeciesInfo, traits: Record<string, string>, declared: boolean): SpeciesScore {
  let matches = 0, mismatches = 0, unknown = 0;
  const matched: string[] = [], conflicts: string[] = [];
  for (const [k, v] of Object.entries(traits)) {
    const values = s.traits[k];
    if (!values || values.length === 0) { unknown++; continue; }
    if (values.includes(v)) { matches++; matched.push(traitLabel(k, v)); } else {
      mismatches++;
      conflicts.push(`${traitLabel(k, v)} (en la ficha: ${values.map((x) => optionLabel(k, x).toLowerCase()).join(' o ')})`);
    }
  }
  return { species: s, matches, mismatches, unknown, matched, conflicts, declared };
}

export function identify(obs: Observation): KeyResult {
  const answered = Object.keys(obs.traits).length;
  const scores = SPECIES.map((s) => score(s, obs.traits, obs.declaredSpeciesId === s.id));
  scores.sort((a, b) => net(b) - net(a) || a.unknown - b.unknown || a.species.commonName.localeCompare(b.species.commonName));
  const d = scores.find((s) => s.declared);
  if (d) {
    const name = `${d.species.commonName} (${d.species.scientificName})`;
    if (d.mismatches > 0) {
      const alternatives = scores.filter((s) => !s.declared && s.mismatches === 0 && s.matches > 0).slice(0, 2);
      return { status: 'INCIERTA', answered, candidates: [d, ...alternatives],
        explanation: `Indicaste ${name}, pero ${d.mismatches} ${d.mismatches === 1 ? 'rasgo no coincide' : 'rasgos no coinciden'}`
          + ` con su ficha botánica: ${d.conflicts.join('; ')}. Revisa esos rasgos o considera las especies alternativas.` };
    }
    if (d.matches >= 2) {
      return { status: 'CONFIRMADA', answered, candidates: [d],
        explanation: `Indicaste ${name} y los ${d.matches} rasgos que describiste coinciden con su ficha botánica, sin contradicciones.` };
    }
    return { status: 'PROBABLE', answered, candidates: [d],
      explanation: `Indicaste ${name}. No hay contradicciones con su ficha, pero describe al menos 2 rasgos (hoja, porte, flor o fruto) para confirmarla.` };
  }
  if (answered === 0) {
    return { status: 'INSUFICIENTE', answered, candidates: [],
      explanation: 'No indicaste la especie ni rasgos de la planta. Las fotografías por sí solas no permiten identificarla: '
        + 'VERDANT no utiliza un modelo de reconocimiento de imágenes. Completa la observación guiada para obtener una identificación.' };
  }
  const compatible = scores.filter((s) => s.matches > 0 && net(s) > 0);
  if (compatible.length === 0) {
    return { status: 'INSUFICIENTE', answered, candidates: [],
      explanation: 'Ninguna especie de la base local coincide con los rasgos indicados. Puede tratarse de una especie que aún no está registrada.' };
  }
  const top = compatible[0];
  const second = compatible.length > 1 ? net(compatible[1]) : Number.NEGATIVE_INFINITY;
  if (answered >= 4 && top.mismatches === 0 && top.matches >= 4 && net(top) - second >= 2) {
    return { status: 'PROBABLE', answered, candidates: compatible.slice(0, 3),
      explanation: `${top.species.commonName} es la única especie de la base local que coincide con los ${top.matches} rasgos `
        + 'indicados sin contradicciones. Para confirmarla, compárala con su ficha o con un ejemplar identificado.' };
  }
  const why = answered < 4
    ? `Con ${answered} ${answered === 1 ? 'rasgo' : 'rasgos'} no es posible distinguir entre varias especies.`
    : 'Varias especies son compatibles con los rasgos indicados.';
  return { status: 'INCIERTA', answered, candidates: compatible.slice(0, 3),
    explanation: `${why} Estas son las más compatibles de la base local; añade rasgos (forma y borde de la hoja, flores, frutos) para afinar.` };
}

// ------------------------------------------------------------------ problemas compatibles

interface ObservedSymptom { description: string; location: string | null; category: string | null }
export interface ProblemMatch { problem: ProblemInfo; score: number; matchedTerms: string[]; linked: boolean }

export function matchProblems(symptoms: ObservedSymptom[], speciesIds: Set<number>, genera: Set<string>): ProblemMatch[] {
  if (symptoms.length === 0) return [];
  const observed = new Set<string>();
  const hinted = new Set<ProblemTypeCode>();
  for (const s of symptoms) {
    stems(s.description).forEach((x) => observed.add(x));
    stems(s.location).forEach((x) => observed.add(x));
    const t = parseType(s.category);
    if (t !== 'DESCONOCIDO') hinted.add(t);
  }
  const matches: ProblemMatch[] = [];
  for (const p of PROBLEMS) {
    const kw = new Set<string>();
    const matchedTerms: string[] = [];
    for (const k of (p.keywords ?? '').split(',')) {
      const ks = stems(k);
      if (ks.size > 0 && [...ks].every((x) => observed.has(x))) { matchedTerms.push(k.trim()); ks.forEach((x) => kw.add(x)); }
    }
    const symptomStems = stems(p.symptoms);
    let textHits = 0;
    observed.forEach((o) => { if (symptomStems.has(o) && !kw.has(o)) textHits++; });
    let sc = matchedTerms.length * 2 + textHits * 0.5;
    if (sc < 1.5) continue;
    if (hinted.has(p.type)) sc += 2;
    const linked = [...p.speciesIds].some((id) => speciesIds.has(id))
      || (!!p.hostsNote && [...genera].some((g) => normalize(p.hostsNote).includes(g)));
    if (linked) sc += 2.5;
    else if (speciesIds.size > 0 && p.speciesIds.size > 0) sc *= 0.4;
    if (sc >= 3) matches.push({ problem: p, score: sc, matchedTerms, linked });
  }
  matches.sort((a, b) => b.score - a.score);
  return matches.slice(0, 6);
}

// ------------------------------------------------------------------ evaluación

export interface Evaluation {
  observation: Observation; images: ImageFeatures[]; key: KeyResult; kbCandidates: SpeciesInfo[];
  problems: ProblemMatch[]; termsBySymptom: Map<string, Set<string>>;
}

export function evaluate(observation: Observation, images: ImageFeatures[]): Evaluation {
  const obs = sanitize(observation);
  const key = identify(obs);
  const candidates = key.candidates.map((c) => c.species);
  const observed: ObservedSymptom[] = [];
  const termsBySymptom = new Map<string, Set<string>>();
  const locationTerms: string[] = [];
  const locationLabels: string[] = [];
  for (const code of obs.locations) {
    const l = locationItem(code);
    if (l) { locationTerms.push(...l.terms); locationLabels.push(l.label.toLowerCase()); }
  }
  for (const code of obs.symptoms) {
    const it = symptomItem(code);
    if (!it) continue;
    termsBySymptom.set(it.code, new Set(it.terms));
    observed.push({ description: `${it.label}. ${it.terms.join(', ')}`, location: locationLabels.join(', '), category: it.category });
  }
  if (observed.length > 0) {
    const extra = [...locationTerms];
    for (const c of obs.context) extra.push(...(contextItem(c)?.terms ?? []));
    if (extra.length) observed.push({ description: extra.join(', '), location: null, category: null });
  }
  const ids = new Set(candidates.map((s) => s.id));
  const genera = new Set(candidates.map((s) => normalize(s.genus)));
  return { observation: obs, images, key, kbCandidates: candidates, problems: matchProblems(observed, ids, genera), termsBySymptom };
}

const identified = (ev: Evaluation) => ev.key.status === 'CONFIRMADA' || ev.key.status === 'PROBABLE';
const topSpecies = (ev: Evaluation) => ev.kbCandidates[0] ?? null;

// ------------------------------------------------------------------ resultado (PLANTEAR)

const HEALTH_LABEL: Record<HealthCode, string> = {
  BUENA: 'Salud aparentemente buena',
  ESTRES: 'Posibles señales de estrés',
  ATENCION: 'Síntomas que requieren atención',
  INDETERMINADO: 'Estado indeterminado por falta de información',
};
const health = (s: HealthCode, rationale: string): Health => ({ status: s, label: HEALTH_LABEL[s], rationale, confidence: null });
const INFECTIOUS = new Set(['HONGO', 'BACTERIA', 'VIRUS', 'PLAGA']);
export const METHOD: Record<string, string> = {
  imagen: 'Análisis local de color, luz y nitidez de cada foto, en tu navegador (sin inteligencia artificial)',
  identificacion: 'Clave de rasgos morfológicos comparada con las fichas de la base botánica',
  diagnostico: 'Síntomas indicados comparados con las fichas de enfermedades y plagas de la base local',
};

const lower = (s: string) => (s ? s.charAt(0).toLowerCase() + s.slice(1) : s);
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

function toConfirm(m: ProblemMatch): string | null {
  const matched = new Set(m.matchedTerms);
  const missing = (m.problem.keywords ?? '').split(',').map((k) => k.trim()).filter((k) => k && !matched.has(k)).slice(0, 4);
  return missing.length ? `Comprueba si también aparece: ${missing.join(', ')}.` : null;
}

function causes(ev: Evaluation): Cause[] {
  let suspected = 0;
  return ev.problems.slice(0, 4).map((m) => {
    const p = m.problem;
    const matched = new Set(m.matchedTerms);
    const fromUser: string[] = [];
    ev.termsBySymptom.forEach((terms, code) => {
      if ([...terms].some((t) => matched.has(t))) { const it = symptomItem(code); if (it) fromUser.push(it.label.toLowerCase()); }
    });
    const generic = p.speciesIds.size === 0;
    const strong = m.matchedTerms.length >= 3 && (m.linked || generic);
    const status = strong && suspected < 2 ? 'SOSPECHADA' : 'HIPOTESIS';
    if (status === 'SOSPECHADA') suspected++;
    let evidence = '';
    if (fromUser.length) evidence += `Coincide con lo que indicaste: ${fromUser.join('; ')}. `;
    if (m.matchedTerms.length) evidence += `Términos de la ficha que coinciden: ${m.matchedTerms.join(', ')}. `;
    if (m.linked) evidence += 'La especie identificada figura como hospedante en la ficha.';
    else if (generic) evidence += 'Problema general que puede afectar a cualquier especie.';
    else if (ev.kbCandidates.length) evidence += 'La especie identificada no figura entre sus hospedantes registrados.';
    const likelihood = status === 'SOSPECHADA' ? (m.score >= 10 ? 'ALTA' : 'MEDIA') : m.score >= 8 ? 'MEDIA' : 'BAJA';
    return { name: p.name, type: p.type, typeLabel: PROBLEM_TYPES[p.type].label, causalAgent: p.causalAgent, likelihood,
      status, evidence: evidence.trim(), knowledgeId: p.id, toConfirm: toConfirm(m) } as Cause;
  });
}

function healthOf(ev: Evaluation, cs: Cause[]): Health {
  const items = ev.observation.symptoms.map(symptomItem).filter((x): x is CatalogSymptom => !!x);
  const indicators = [...new Set(ev.images.flatMap((f) => f.indicators.map((i) => i.label.toLowerCase())))];
  const indicatorText = indicators.length ? ` El análisis de color detectó: ${indicators.join('; ')}.` : '';
  if (items.length) {
    const grave = items.filter((i) => i.severity === 'grave').length;
    const moderate = items.filter((i) => i.severity === 'moderada').length;
    const widespread = ev.observation.extent === 'toda';
    const sus = cs.find((c) => c.status === 'SOSPECHADA' && INFECTIOUS.has(c.type));
    const attention = grave > 0 || moderate >= 2 || (widespread && moderate > 0) || !!sus;
    const extent = !ev.observation.extent ? '' : ev.observation.extent === 'pocas' ? ' Afecta a unas pocas hojas.'
      : ev.observation.extent === 'varias' ? ' Afecta a varias partes de la planta.' : ' Afecta a casi toda la planta.';
    const rationale = `Indicaste ${items.length} ${items.length === 1 ? 'síntoma' : 'síntomas'}`
      + (grave > 0 ? `, ${grave} de ellos considerados graves en la base local` : '') + '.' + extent
      + (sus ? ` Coinciden con un problema transmisible registrado en la base local: ${sus.name}. Conviene actuar pronto.` : '')
      + indicatorText;
    return health(attention ? 'ATENCION' : 'ESTRES', rationale.trim());
  }
  if (ev.observation.noSymptoms) {
    return indicators.length
      ? health('INDETERMINADO', 'Indicaste que no ves síntomas, pero el análisis de color muestra indicios que conviene revisar.' + indicatorText)
      : health('BUENA', 'Indicaste que no ves síntomas y el análisis de color de las fotos no muestra indicios relevantes.');
  }
  return health('INDETERMINADO', 'No indicaste síntomas ni confirmaste que la planta esté sana, así que no es posible evaluar su salud con seguridad.' + indicatorText);
}

const problemById = (ev: Evaluation, id: string | null) => ev.problems.find((m) => m.problem.id === id)?.problem ?? null;

function mainRecommendation(ev: Evaluation, cs: Cause[], hs: HealthCode): string {
  if (cs.length) {
    const top = cs[0];
    const t = firstSentence(problemById(ev, top.knowledgeId)?.treatment);
    if (top.status === 'SOSPECHADA') {
      return `Se sospecha ${lower(top.name)}. ${top.toConfirm ? top.toConfirm + ' ' : ''}${t ? 'Si se confirma: ' + t : ''}`.trim();
    }
    return `Antes de tratar, comprueba la hipótesis principal (${top.name})${top.toConfirm ? ': ' + lower(top.toConfirm) : '.'}`;
  }
  if (ev.observation.symptoms.length) {
    return 'Los síntomas indicados no coinciden con ningún problema registrado en la base local. Revisa riego, luz y drenaje y, '
      + 'si los síntomas avanzan, consulta a un especialista en sanidad vegetal.';
  }
  if (hs === 'BUENA') {
    const care = identified(ev) ? firstSentence(topSpecies(ev)?.growingConditions) : null;
    return 'La planta no muestra síntomas: mantén sus cuidados habituales y revísala cada semana.' + (care ? ' Condiciones recomendadas: ' + care : '');
  }
  return 'Completa la observación guiada (síntomas o «No veo síntomas») para evaluar el estado de la planta.';
}

function recommendations(ev: Evaluation, cs: Cause[], hs: HealthCode): string[] {
  const out: string[] = [];
  if (cs.length) {
    const p = problemById(ev, cs[0].knowledgeId);
    if (p) {
      const prev = firstSentence(p.prevention);
      if (prev) out.push(`Prevención (${p.name}): ${prev}`);
      if (INFECTIOUS.has(p.type)) out.push('Aísla la planta de otras cercanas hasta aclarar la causa y retira las partes muy dañadas.');
    }
  }
  const ctx = ev.observation.context;
  if (ctx.includes('riego_frecuente')) out.push('Deja secar la capa superior del sustrato entre riegos y comprueba que la maceta drena.');
  if (ctx.includes('sustrato_seco')) out.push('Riega en profundidad cuando el sustrato esté seco y evita ciclos de sequía extrema.');
  if (ctx.includes('sol_intenso')) out.push('Aclimata la planta al sol de forma gradual y protégela en las horas de más calor.');
  if (ctx.includes('frio')) out.push('Protege la planta del frío y espera a que rebrote antes de podar lo dañado.');
  const s = identified(ev) ? topSpecies(ev) : null;
  if (s?.growingConditions && out.length < 4) out.push(`Cuidados de ${lower(s.commonName)}: ${firstSentence(s.growingConditions)}`);
  if (hs === 'BUENA' && out.length === 0) out.push('Revisa la planta cada semana, incluido el envés de las hojas.');
  return out;
}

function additionalInfo(ev: Evaluation, cs: Cause[]): string[] {
  const out: string[] = [];
  if (ev.key.status === 'INSUFICIENTE') out.push('Indica la especie si la conoces o describe la planta (porte, tipo y borde de la hoja, flores, frutos).');
  if (ev.key.status === 'INCIERTA') out.push('Añade rasgos que distingan las especies compatibles: forma y borde de la hoja, flores o frutos.');
  if (ev.key.status === 'PROBABLE') out.push('Para confirmar la especie, compárala con la ficha botánica o con un ejemplar identificado.');
  if (cs.length && ev.observation.locations.length === 0) out.push('Indica dónde aparecen los síntomas (hojas viejas, hojas jóvenes, envés, frutos) para distinguir causas.');
  if (cs.length && ev.observation.context.length === 0) out.push('Indica el riego y la exposición recientes: ayudan a separar problemas de cultivo de enfermedades.');
  return out;
}

function requestedPhotos(ev: Evaluation): string[] {
  const out = ev.images.filter((f) => f.qualityIssues.length)
    .map((f) => `Repite la foto ${f.slot} (${f.role.toLowerCase()}): ${f.qualityIssues.join(' ').toLowerCase()}`);
  if (ev.observation.symptoms.length && !ev.images.some((f) => f.slot === 3)) {
    out.push('Un primer plano de la zona con síntomas (hueco 3) ayudaría a revisarlos.');
  }
  return out;
}

function knowledgeNotices(ev: Evaluation): string[] {
  const out: string[] = [];
  const s = topSpecies(ev);
  if (s) {
    if (!s.taxonomyVerified) out.push(`La taxonomía de la ficha de ${s.scientificName} aún no se ha verificado con GBIF.`);
    if (!s.sources.length) out.push(`La ficha de ${s.scientificName} no tiene fuentes registradas.`);
  }
  for (const m of ev.problems.slice(0, 4)) {
    const missing: string[] = [];
    if (!m.problem.treatment) missing.push('tratamiento');
    if (m.problem.kind === 'ENFERMEDAD' && !m.problem.prevention) missing.push('prevención');
    if (!m.problem.sources.length) missing.push('fuentes');
    if (missing.length) out.push(`La ficha «${m.problem.name}» está incompleta (falta: ${missing.join(', ')}).`);
  }
  return out;
}

function localSources(ev: Evaluation): SourceRef[] {
  const refs: SourceRef[] = [];
  const seen = new Set<string>();
  const add = (r: SourceRef) => { if (r.url && !seen.has(r.url)) { seen.add(r.url); refs.push(r); } };
  const s = topSpecies(ev);
  if (s) s.sources.forEach((src) => add({ name: src.name, url: searchLink(src, s.scientificName), kind: 'BASE_LOCAL', note: `Referencia registrada en la ficha de ${s.scientificName}` }));
  for (const m of ev.problems.slice(0, 4)) {
    const term = searchTerm(m.problem.causalAgent, m.problem.name);
    m.problem.sources.forEach((src) => add({ name: src.name, url: searchLink(src, term), kind: 'BASE_LOCAL', note: `Referencia registrada para: ${m.problem.name}` }));
  }
  return refs.slice(0, 8);
}

export function initial(id: string, ev: Evaluation): AnalysisResult {
  const images = ev.images;
  const createdAt = new Date().toISOString();
  const requested = requestedPhotos(ev);
  if (!images.some((f) => f.usable)) {
    const issues = images.flatMap((f) => f.qualityIssues.map((q) => `Foto ${f.slot}: ${q}`));
    if (!requested.length) requested.push('Una fotografía nítida de la planta completa con buena luz natural');
    return { analysisId: id, createdAt, status: 'NEEDS_MORE_PHOTOS',
      message: `Las fotografías no permiten un análisis fiable${issues.length ? ': ' + issues.join(' ') : '.'} Para no darte un resultado inventado, te pedimos fotografías nuevas.`,
      identification: null, health: health('INDETERMINADO', 'Información visual insuficiente.'), symptoms: [], causes: [],
      mainRecommendation: 'Toma las fotografías solicitadas y repite el análisis.', recommendations: [], additionalInfoNeeded: [],
      requestedPhotos: requested, sources: [], notices: [], imageAnalysis: images, suggestedChecks: [], method: METHOD };
  }
  const key = ev.key;
  const candidates: Candidate[] = key.candidates.map((sc) => ({
    commonName: sc.species.commonName, scientificName: sc.species.scientificName, family: sc.species.family,
    genus: sc.species.genus, confidence: Math.round(compatibility(sc) * 100) / 100, keyFeatures: sc.matched,
    conflicts: sc.conflicts, inKnowledgeBase: true, speciesId: sc.species.id, declared: sc.declared,
  }));
  const best = candidates[0];
  const headline = !best ? 'Especie no identificada' : key.status === 'CONFIRMADA' ? `${best.commonName} (${best.scientificName})`
    : key.status === 'PROBABLE' ? `Probablemente ${best.commonName} (${best.scientificName})` : 'Especies compatibles con lo observado';
  const tr = ev.observation.traits;
  const join = (...codes: string[]) => { const p = codes.filter((c) => tr[c]).map((c) => traitLabel(c, tr[c])); return p.length ? p.join('; ') : null; };
  const s = topSpecies(ev);
  const symptoms: Symptom[] = [];
  const locs = ev.observation.locations.map((c) => locationItem(c)?.label).filter(Boolean) as string[];
  for (const code of ev.observation.symptoms) {
    const it = symptomItem(code);
    if (!it) continue;
    const t = parseType(it.category);
    symptoms.push({ description: it.label, location: locs.length ? locs.join(', ') : null, category: t,
      categoryLabel: t === 'DESCONOCIDO' ? 'Origen por determinar' : 'Sugiere: ' + PROBLEM_TYPES[t].label.toLowerCase(),
      severity: it.severity, origin: 'REPORTADO' });
  }
  for (const f of images) for (const ind of f.indicators) {
    symptoms.push({ description: `${ind.label}. ${ind.detail}`, location: `Foto ${f.slot}`, category: 'DESCONOCIDO',
      categoryLabel: 'Indicio de imagen sin confirmar', severity: null, origin: 'INDICIO_IMAGEN' });
  }
  const cs = causes(ev);
  const h = healthOf(ev, cs);
  const reported = new Set(ev.observation.symptoms);
  const suggested = [...new Set(images.flatMap((f) => f.indicators.flatMap((i) => i.relatedSymptoms))
    .filter((c) => !reported.has(c)).map((c) => symptomItem(c)?.label).filter(Boolean) as string[])].slice(0, 6);
  const notices = knowledgeNotices(ev);
  if (images.some((f) => f.indicators.length)) {
    notices.push('Los indicios de imagen se calculan por color y pueden deberse a la luz, al fondo o a la variedad de la planta. '
      + 'No son un diagnóstico: confírmalos en la observación guiada.');
  }
  const message = key.status === 'CONFIRMADA' ? 'Análisis completado. La especie está confirmada por la información que aportaste.'
    : key.status === 'PROBABLE' ? 'Análisis completado. La identificación es probable; revisa los detalles.'
      : key.status === 'INCIERTA' ? 'Análisis completado. Hay varias especies compatibles: añade rasgos para afinar.'
        : 'Análisis completado con información insuficiente para identificar la especie.';
  return {
    analysisId: id, createdAt, status: 'COMPLETED', message,
    identification: {
      status: key.status, statusLabel: STATUS_LABEL[key.status], explanation: key.explanation,
      ambiguous: key.status === 'INCIERTA' || key.status === 'INSUFICIENTE', headline, candidates,
      distinguishingFeatures: best && best.keyFeatures.length
        ? `Rasgos que coinciden con la ficha de ${best.commonName}: ${best.keyFeatures.join('; ')}.` : null,
      details: {
        description: s?.description ?? null, morphology: s?.morphology ?? null, leaves: s?.leaves ?? null,
        flowersFruits: s?.flowersFruits ?? null, distribution: s?.distribution ?? null, growingConditions: s?.growingConditions ?? null,
        observedLeaves: join('leafType', 'leafShape', 'leafMargin', 'leafTexture'), observedFlowersFruits: join('flowerColor', 'fruit'),
        observedHabit: join('habit', 'aroma', 'spines', 'latex'), taxonomyVerified: !!s?.taxonomyVerified,
      },
    },
    health: h, symptoms, causes: cs, mainRecommendation: mainRecommendation(ev, cs, h.status),
    recommendations: recommendations(ev, cs, h.status), additionalInfoNeeded: additionalInfo(ev, cs), requestedPhotos: requested,
    sources: localSources(ev), notices, imageAnalysis: images, suggestedChecks: suggested, method: METHOD,
  };
}

// ------------------------------------------------------------------ informes

export function identificationLine(r: AnalysisResult): string {
  const id = r.identification!;
  const best = id.candidates[0];
  if (!best) return 'Especie no identificada (información insuficiente)';
  if (id.status === 'CONFIRMADA') return `${best.commonName} (${best.scientificName}) — confirmada`;
  if (id.status === 'PROBABLE') return `Probablemente ${best.commonName} (${best.scientificName})`;
  return 'Incierta. Compatibles: ' + id.candidates.map((c) => `${c.commonName} (${c.scientificName})`).join(', ');
}

export function quick(r: AnalysisResult): QuickReport {
  const id = r.identification!;
  let summary = `${id.statusLabel}. ${r.health.label}: ${r.health.rationale}`;
  if (r.causes.length) summary += (r.causes[0].status === 'SOSPECHADA' ? ' Enfermedad o problema sospechado: ' : ' Hipótesis principal: ') + r.causes[0].name + '.';
  return {
    analysisId: r.analysisId, generatedAt: new Date().toISOString(), identification: identificationLine(r),
    scientificName: id.candidates[0]?.scientificName ?? null, health: r.health, summary,
    symptoms: r.symptoms.map((s) => (s.origin === 'INDICIO_IMAGEN' ? 'Indicio de imagen: ' : '') + s.description),
    causes: r.causes.slice(0, 3), mainRecommendation: r.mainRecommendation, sources: r.sources, notices: r.notices,
    identificationStatus: id.status, method: 'Base de conocimiento local VERDANT (sin inteligencia artificial)',
  };
}

export interface Evidence { sourceCode: string; sourceName: string; title: string; url: string }

export function complete(r: AnalysisResult, ev: Evaluation, external: Evidence[], statuses: SourceStatus[], notices: string[]): CompleteReport {
  const s = topSpecies(ev);
  const refs: { id: string; ref: SourceRef }[] = [];
  const byKnowledge = new Map<string, string>();
  let n = 1;
  if (s) refs.push({ id: 'S' + n++, ref: { name: `Base local VERDANT — ficha de ${s.scientificName}${suffix(s.sources)}`, url: bestLink(s.sources, s.scientificName), kind: 'BASE_LOCAL', note: null } });
  for (const m of ev.problems) {
    const sid = 'S' + n++;
    byKnowledge.set(m.problem.id, sid);
    refs.push({ id: sid, ref: { name: `Base local VERDANT — ${m.problem.name}${suffix(m.problem.sources)}`, url: bestLink(m.problem.sources, searchTerm(m.problem.causalAgent, m.problem.name)), kind: 'BASE_LOCAL', note: null } });
  }
  for (const e of external) refs.push({ id: 'S' + n++, ref: { name: `${e.sourceName} — ${e.title.replace(/^[A-Z]+: /, '')}`, url: e.url, kind: 'API', note: 'Consultada en tiempo real durante este análisis' } });
  const differential: Differential[] = ev.problems.slice(0, 5).map((m, i) => {
    const c = r.causes[i] && r.causes[i].knowledgeId === m.problem.id ? r.causes[i] : null;
    const status = c ? c.status : 'HIPOTESIS';
    let against = toConfirm(m) ?? '';
    if (!m.linked && m.problem.speciesIds.size > 0 && ev.kbCandidates.length) against = (against + ' La especie identificada no figura entre sus hospedantes registrados.').trim();
    const sid = byKnowledge.get(m.problem.id);
    const ref = refs.find((x) => x.id === sid);
    return { name: m.problem.name, type: m.problem.type, typeLabel: PROBLEM_TYPES[m.problem.type].label, causalAgent: m.problem.causalAgent,
      likelihood: status === 'SOSPECHADA' ? (m.score >= 10 ? 'ALTA' : 'MEDIA') : m.score >= 8 ? 'MEDIA' : 'BAJA', status,
      evidenceFor: c ? c.evidence : `Síntomas coincidentes: ${m.matchedTerms.join(', ')}.`, evidenceAgainst: against || null,
      citations: ref ? [`[${ref.id}] ${ref.ref.name}`] : [] };
  });
  const treatments: string[] = [];
  const prevention: string[] = [];
  if (ev.problems.length) {
    const top = ev.problems[0].problem;
    const suspected = r.causes[0]?.status === 'SOSPECHADA';
    for (const x of sentences(top.treatment, 4)) treatments.push(suspected ? x : `Si se confirma ${lower(top.name)}: ${x}`);
    prevention.push(...sentences(top.prevention, 3));
  }
  if (s?.growingConditions && prevention.length < 5) prevention.push(`Condiciones de cultivo de ${lower(s.commonName)}: ${firstSentence(s.growingConditions)}`);
  const summary = `${r.identification!.statusLabel}: ${identificationLine(r)}. Estado: ${r.health.label.toLowerCase()}. `
    + (differential.length === 0
      ? (ev.observation.symptoms.length ? 'Los síntomas indicados no coinciden con ningún problema registrado en la base local.'
        : 'No se indicaron síntomas, por lo que no hay diagnóstico diferencial.')
      : (differential[0].status === 'SOSPECHADA' ? 'Problema sospechado: ' : 'Hipótesis con mayor coincidencia: ') + differential[0].name + '.');
  const characteristics = s ? `${s.description ?? ''} ${s.morphology ?? ''} ${s.leaves ?? ''}`.trim().slice(0, 700) : null;
  return {
    analysisId: r.analysisId, generatedAt: new Date().toISOString(), identification: r.identification!, speciesCharacteristics: characteristics,
    health: r.health, symptoms: r.symptoms, executiveSummary: summary, differential,
    differentialNotes: differential.length > 1 ? 'Las causas se ordenan por coincidencia de síntomas con las fichas de la base local. '
      + 'Ninguna se da por confirmada: la confirmación requiere examen presencial o análisis de laboratorio.' : null,
    mainRecommendation: r.mainRecommendation, treatments: treatments.slice(0, 5), prevention: prevention.slice(0, 5),
    additionalInfoNeeded: r.additionalInfoNeeded, bibliography: refs.map((x) => x.ref), externalSources: statuses, notices,
    method: 'Base de conocimiento local VERDANT y fuentes especializadas (sin inteligencia artificial)',
  };
}

function suffix(sources: SourceInfo[]): string {
  return sources.length ? ` (referencias: ${sources.map((s) => s.code).join(', ')})` : '';
}
