// Tipos que reflejan las respuestas del backend (ai.verdant.service.model).

export interface SourceRef { name: string; url: string | null; kind: 'API' | 'BASE_LOCAL' | 'VERIFICAR' | 'MODELO'; note: string | null }
export interface Candidate {
  commonName: string; scientificName: string; family: string; genus: string;
  /** Compatibilidad (0-1): proporción de rasgos comparables que coinciden con la ficha. */
  confidence: number; keyFeatures: string[]; conflicts: string[]; inKnowledgeBase: boolean; speciesId: number | null;
  declared: boolean;
  /** Qué modelo o fuente respalda la candidata (Pl@ntNet, MobileCLIP, modelo de hojas). */
  source?: string;
}
export interface Details {
  description: string | null; morphology: string | null; leaves: string | null; flowersFruits: string | null;
  distribution: string | null; growingConditions: string | null; observedLeaves: string | null;
  observedFlowersFruits: string | null; observedHabit: string | null; taxonomyVerified: boolean;
}
export type IdentificationStatus = 'CONFIRMADA' | 'PROBABLE' | 'INCIERTA' | 'INSUFICIENTE';
export interface Identification {
  status: IdentificationStatus; statusLabel: string; explanation: string; ambiguous: boolean; headline: string; candidates: Candidate[]; distinguishingFeatures: string | null; details: Details | null;
}
export type HealthCode = 'BUENA' | 'ESTRES' | 'ATENCION' | 'INDETERMINADO';
export interface Health { status: HealthCode; label: string; rationale: string | null; confidence: number | null }
export interface Symptom {
  description: string; location: string | null; category: string; categoryLabel: string; severity: string | null;
  origin: 'REPORTADO' | 'INDICIO_IMAGEN' | 'DETECTADO_MODELO';
}
export interface Cause {
  name: string; type: string; typeLabel: string; causalAgent: string | null; likelihood: 'ALTA' | 'MEDIA' | 'BAJA';
  status: 'SOSPECHADA' | 'HIPOTESIS'; evidence: string | null; knowledgeId: string | null; toConfirm: string | null;
}
export interface ImageIndicator { code: string; label: string; detail: string; relatedSymptoms: string[] }
export interface ImageFeatures {
  slot: number; role: string; width: number; height: number; vegetationPct: number; yellowPct: number;
  lesionPct: number; whitishPct: number; spotCount: number; brightness: number; sharpness: number;
  qualityIssues: string[]; indicators: ImageIndicator[]; usable: boolean;
}
export interface AnalysisResult {
  analysisId: string; createdAt: string;
  status: 'COMPLETED' | 'NEEDS_MORE_PHOTOS'; message: string;
  identification: Identification | null; health: Health; symptoms: Symptom[]; causes: Cause[];
  mainRecommendation: string | null; recommendations: string[]; additionalInfoNeeded: string[];
  requestedPhotos: string[]; sources: SourceRef[]; notices: string[]; imageAnalysis: ImageFeatures[];
  suggestedChecks: string[]; method: Record<string, string>;
}
export interface QuickReport {
  analysisId: string; generatedAt: string; identification: string; scientificName: string | null;
  health: Health; summary: string | null; symptoms: string[]; causes: Cause[]; mainRecommendation: string | null;
  sources: SourceRef[]; notices: string[]; identificationStatus: IdentificationStatus; method: string;
}
export interface Differential {
  name: string; type: string; typeLabel: string; causalAgent: string | null; likelihood: string; status: string;
  evidenceFor: string | null; evidenceAgainst: string | null; citations: string[];
}
export interface SourceStatus { sourceCode: string; sourceName: string; ok: boolean; results: number; message: string }
export interface CompleteReport {
  analysisId: string; generatedAt: string; identification: Identification;
  speciesCharacteristics: string | null; health: Health; symptoms: Symptom[]; executiveSummary: string | null;
  differential: Differential[]; differentialNotes: string | null; mainRecommendation: string | null;
  treatments: string[]; prevention: string[]; additionalInfoNeeded: string[]; bibliography: SourceRef[];
  externalSources: SourceStatus[]; notices: string[]; method: string;
}
export interface PlatformStatus {
  analysisAvailable: boolean; analysisMode: string; analysisDescription: string; maxFileMb: number;
  photoRetentionMinutes: number; analysesPerDayPerIp: number;
  externalSources: { code: string; name: string; enabled: boolean }[];
}
export interface ApiErrorBody { code: string; message: string; details?: string[]; retryable: boolean; provider?: string | null }

export interface KbSource { code: string; name: string; url: string; type: string; specialty: string | null; reliability: number; apiConnector: boolean; lastReviewed: string | null; link: string }
export interface KbSpecies {
  id: number; scientificName: string; commonName: string; otherCommonNames: string | null; family: string; genus: string;
  description: string | null; morphology: string | null; leaves: string | null; flowersFruits: string | null;
  distribution: string | null; growingConditions: string | null; taxonomyVerified: boolean; verificationNote: string | null;
  gbifKey: number | null; sources: KbSource[]; updatedAt: string; relatedProblems: string[];
}
export interface KbProblem {
  id: number; kind: 'ENFERMEDAD' | 'PLAGA'; name: string; scientificName: string | null; type: string; causalAgent: string | null;
  symptoms: string; hostsNote: string | null; affectedSpecies: string[]; favorableConditions: string | null;
  prevention: string | null; treatment: string | null; sources: KbSource[]; updatedAt: string;
}
export interface Page<T> { items: T[]; page: number; totalPages: number; total: number }

// Vocabulario de síntomas de la base (antiguo catálogo de observación; ya no se pregunta al usuario)
export interface CatalogOption { code: string; label: string }
export interface CatalogTrait { code: string; label: string; help: string | null; options: CatalogOption[] }
export interface CatalogSymptom { code: string; label: string; terms: string[]; category: string; severity: string; hint: string | null }
export interface CatalogTermOption { code: string; label: string; terms: string[] }
export interface ObservationCatalog {
  version: number; traits: CatalogTrait[]; symptomGroups: { group: string; items: CatalogSymptom[] }[];
  locations: CatalogTermOption[]; context: CatalogTermOption[]; extent: CatalogOption[];
}

// Reconocimiento visual automático (modelos ejecutados en el navegador o en el servidor)
export type OrganCode = 'HOJA' | 'FLOR' | 'FRUTO' | 'PLANTA' | 'ARBOL' | 'JARDIN' | 'PERSONA' | 'EDIFICIO' | 'ANIMAL' | 'OBJETO' | 'BORROSA';
export interface ScoredLabel { label: string; prob: number }
export interface ClefPrediction { species: string; genus: string; family: string; prob: number }
export interface ClipPrediction { key: string; kb: string | null; es: string | null; prob: number }
export interface DiseasePrediction { index: number; prob: number }
export interface PhotoVision {
  slot: number; organs: { code: OrganCode; prob: number }[]; clef: ClefPrediction[];
  /** Masa de probabilidad de Pl@ntNet por especie de la base local (nombre científico) y por familia principal. */
  clefKb: Record<string, number>; topFamily: { family: string; prob: number } | null;
  clip: ClipPrediction[]; disease: DiseasePrediction | null; diseaseTop3: DiseasePrediction[];
}
export interface VisualFindings {
  photos: PhotoVision[]; models: string[]; diseaseModelAvailable: boolean;
  /** Especies de la base local que Pl@ntNet puede reconocer (las demás se buscan con MobileCLIP). */
  kbInClef: string[];
}
