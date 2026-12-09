// Tipos que reflejan las respuestas del backend (ai.verdant.service.model).

export interface SourceRef { name: string; url: string | null; kind: 'API' | 'BASE_LOCAL' | 'VERIFICAR'; note: string | null }
export interface Candidate {
  commonName: string; scientificName: string; family: string; genus: string;
  confidence: number; keyFeatures: string[]; inKnowledgeBase: boolean; speciesId: number | null;
}
export interface Details {
  description: string | null; morphology: string | null; leaves: string | null; flowersFruits: string | null;
  distribution: string | null; growingConditions: string | null; observedLeaves: string | null;
  observedFlowersFruits: string | null; observedHabit: string | null; taxonomyVerified: boolean;
}
export interface Identification {
  ambiguous: boolean; headline: string; candidates: Candidate[]; distinguishingFeatures: string | null; details: Details | null;
}
export type HealthCode = 'BUENA' | 'ESTRES' | 'ATENCION' | 'INDETERMINADO';
export interface Health { status: HealthCode; label: string; rationale: string | null; confidence: number | null }
export interface Symptom { description: string; location: string | null; category: string; categoryLabel: string; severity: string | null }
export interface Cause {
  name: string; type: string; typeLabel: string; causalAgent: string | null; likelihood: 'ALTA' | 'MEDIA' | 'BAJA';
  status: 'HIPOTESIS' | 'PROBABLE'; evidence: string | null; knowledgeId: string | null;
}
export interface AnalysisResult {
  analysisId: string; createdAt: string; demo: boolean;
  status: 'COMPLETED' | 'NEEDS_MORE_PHOTOS' | 'NOT_A_PLANT'; message: string;
  identification: Identification | null; health: Health; symptoms: Symptom[]; causes: Cause[];
  mainRecommendation: string | null; recommendations: string[]; additionalInfoNeeded: string[];
  requestedPhotos: string[]; sources: SourceRef[]; notices: string[]; providers: Record<string, string>;
}
export interface QuickReport {
  analysisId: string; generatedAt: string; demo: boolean; identification: string; scientificName: string;
  health: Health; summary: string | null; symptoms: string[]; causes: Cause[]; mainRecommendation: string | null;
  sources: SourceRef[]; notices: string[]; reasoningProvider: string;
}
export interface Differential {
  name: string; type: string; typeLabel: string; causalAgent: string | null; likelihood: string; status: string;
  evidenceFor: string | null; evidenceAgainst: string | null; citations: string[];
}
export interface SourceStatus { sourceCode: string; sourceName: string; ok: boolean; results: number; message: string }
export interface CompleteReport {
  analysisId: string; generatedAt: string; demo: boolean; identification: Identification;
  speciesCharacteristics: string | null; health: Health; symptoms: Symptom[]; executiveSummary: string | null;
  differential: Differential[]; differentialNotes: string | null; mainRecommendation: string | null;
  treatments: string[]; prevention: string[]; additionalInfoNeeded: string[]; bibliography: SourceRef[];
  externalSources: SourceStatus[]; notices: string[]; reasoningProvider: string;
}
export interface PlatformStatus {
  demoMode: boolean; analysisAvailable: boolean; maxFileMb: number; photoRetentionMinutes: number;
  vision: { provider: string; model: string; configured: boolean };
  reasoning: { provider: string; quickModel: string; completeModel: string; configured: boolean };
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
