// Base de conocimiento botánica empaquetada con la página (mismos archivos JSON que usa el backend Java).
import sourcesJson from '@kb/knowledge/01-sources.json';
import speciesJson from '@kb/knowledge/02-species.json';
import diseasesJson from '@kb/knowledge/03-diseases.json';
import pestsJson from '@kb/knowledge/04-pests.json';
import catalogJson from '@kb/catalog/observation-catalog.json';
import type { ObservationCatalog } from '../types';

export interface SourceInfo {
  code: string; name: string; url: string; searchUrlTemplate: string | null; sourceType: string;
  specialty: string | null; reliability: number; apiConnector: boolean; lastReviewed: string | null;
}
export interface SpeciesInfo {
  id: number; scientificName: string; commonName: string; otherCommonNames: string | null; family: string; genus: string;
  description: string | null; morphology: string | null; leaves: string | null; flowersFruits: string | null;
  distribution: string | null; growingConditions: string | null; taxonomyVerified: boolean;
  sources: SourceInfo[]; traits: Record<string, string[]>;
}
export type ProblemTypeCode = 'HONGO' | 'BACTERIA' | 'VIRUS' | 'PLAGA' | 'DEFICIENCIA_NUTRICIONAL' | 'ESTRES_AMBIENTAL'
  | 'RIEGO' | 'DANO_FISICO' | 'DESCONOCIDO';
export interface ProblemInfo {
  id: string; dbId: number; kind: 'ENFERMEDAD' | 'PLAGA'; name: string; scientificName: string | null; type: ProblemTypeCode;
  causalAgent: string | null; symptoms: string; keywords: string | null; hostsNote: string | null;
  favorableConditions: string | null; prevention: string | null; treatment: string | null;
  speciesIds: Set<number>; affectedSpecies: string[]; sources: SourceInfo[];
}

export const PROBLEM_TYPES: Record<ProblemTypeCode, { label: string; short: string }> = {
  HONGO: { label: 'Enfermedad causada por hongos u oomicetos', short: 'Hongo / oomiceto' },
  BACTERIA: { label: 'Enfermedad bacteriana', short: 'Bacteria' },
  VIRUS: { label: 'Enfermedad viral', short: 'Virus' },
  PLAGA: { label: 'Plaga', short: 'Plaga' },
  DEFICIENCIA_NUTRICIONAL: { label: 'Deficiencia nutricional', short: 'Nutrición' },
  ESTRES_AMBIENTAL: { label: 'Estrés ambiental', short: 'Ambiental' },
  RIEGO: { label: 'Problema de riego', short: 'Riego' },
  DANO_FISICO: { label: 'Daño físico', short: 'Daño físico' },
  DESCONOCIDO: { label: 'Origen no determinado', short: 'Indeterminado' },
};

export function parseType(v: string | null | undefined): ProblemTypeCode {
  const t = (v ?? '').trim().toUpperCase();
  return (t in PROBLEM_TYPES ? t : 'DESCONOCIDO') as ProblemTypeCode;
}

export function searchLink(s: SourceInfo, term: string | null): string {
  if (!s.searchUrlTemplate || !term) return s.url;
  return s.searchUrlTemplate.replace('{q}', encodeURIComponent(term));
}

interface RawSource { code: string; name: string; url: string; searchUrlTemplate?: string; sourceType: string; specialty?: string; reliability?: number; apiConnector?: boolean; lastReviewed?: string }

const sources = new Map<string, SourceInfo>();
for (const s of (sourcesJson as { sources: RawSource[] }).sources) {
  sources.set(s.code, {
    code: s.code, name: s.name, url: s.url, searchUrlTemplate: s.searchUrlTemplate ?? null, sourceType: s.sourceType,
    specialty: s.specialty ?? null, reliability: s.reliability ?? 3, apiConnector: !!s.apiConnector,
    lastReviewed: s.lastReviewed ?? null,
  });
}
const src = (codes?: string[]) => (codes ?? []).map((c) => sources.get(c)).filter((x): x is SourceInfo => !!x);

type RawSpecies = Omit<SpeciesInfo, 'id' | 'sources' | 'taxonomyVerified' | 'traits'> & { sources?: string[]; traits?: Record<string, string[]> };
export const SPECIES: SpeciesInfo[] = (speciesJson as unknown as { species: RawSpecies[] }).species.map((s, i) => ({
  ...s,
  otherCommonNames: s.otherCommonNames ?? null, description: s.description ?? null, morphology: s.morphology ?? null,
  leaves: s.leaves ?? null, flowersFruits: s.flowersFruits ?? null, distribution: s.distribution ?? null,
  growingConditions: s.growingConditions ?? null,
  id: i + 1, taxonomyVerified: false, sources: src(s.sources), traits: s.traits ?? {},
}));
const speciesByName = new Map(SPECIES.map((s) => [s.scientificName.toLowerCase(), s]));
const ids = (names?: string[]) => new Set((names ?? []).map((n) => speciesByName.get(n.toLowerCase())?.id)
  .filter((x): x is number => x !== undefined));

interface RawDisease { name: string; type: string; causalAgent?: string; symptoms: string; keywords?: string; affectedSpecies?: string[]; hostsNote?: string; favorableConditions?: string; prevention?: string; treatment?: string; sources?: string[] }
interface RawPest { commonName: string; scientificName?: string; affectedSpecies?: string[]; hostsNote?: string; symptoms: string; keywords?: string; control?: string; sources?: string[] }

export const PROBLEMS: ProblemInfo[] = [
  ...(diseasesJson as { diseases: RawDisease[] }).diseases.map((d, i): ProblemInfo => ({
    id: 'D' + (i + 1), dbId: i + 1, kind: 'ENFERMEDAD', name: d.name, scientificName: null, type: parseType(d.type),
    causalAgent: d.causalAgent ?? null, symptoms: d.symptoms, keywords: d.keywords ?? null, hostsNote: d.hostsNote ?? null,
    favorableConditions: d.favorableConditions ?? null, prevention: d.prevention ?? null, treatment: d.treatment ?? null,
    speciesIds: ids(d.affectedSpecies), affectedSpecies: d.affectedSpecies ?? [], sources: src(d.sources),
  })),
  ...(pestsJson as { pests: RawPest[] }).pests.map((p, i): ProblemInfo => ({
    id: 'P' + (i + 1), dbId: 1000 + i + 1, kind: 'PLAGA', name: p.commonName, scientificName: p.scientificName ?? null,
    type: 'PLAGA', causalAgent: p.scientificName ?? null, symptoms: p.symptoms, keywords: p.keywords ?? null,
    hostsNote: p.hostsNote ?? null, favorableConditions: null, prevention: null, treatment: p.control ?? null,
    speciesIds: ids(p.affectedSpecies), affectedSpecies: p.affectedSpecies ?? [], sources: src(p.sources),
  })),
];

export const SOURCES: SourceInfo[] = [...sources.values()];
export const CATALOG = catalogJson as unknown as ObservationCatalog;

export function traitLabel(trait: string, option: string): string {
  const t = CATALOG.traits.find((x) => x.code === trait);
  if (!t) return `${trait}: ${option}`;
  return `${t.label}: ${optionLabel(trait, option)}`;
}
export function optionLabel(trait: string, option: string): string {
  const t = CATALOG.traits.find((x) => x.code === trait);
  return t?.options.find((o) => o.code === option)?.label ?? option;
}
export const symptomItem = (code: string) => CATALOG.symptomGroups.flatMap((g) => g.items).find((i) => i.code === code);
export const locationItem = (code: string) => CATALOG.locations.find((l) => l.code === code);
export const contextItem = (code: string) => CATALOG.context.find((c) => c.code === code);
