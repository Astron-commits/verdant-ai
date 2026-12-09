package ai.verdant.service.model;

import java.time.Instant;
import java.util.List;

import ai.verdant.search.SourceStatus;

/** Informe completo: base local + fuentes especializadas y diagnóstico diferencial. */
public record CompleteReport(
        String analysisId,
        Instant generatedAt,
        AnalysisResult.Identification identification,
        String speciesCharacteristics,
        AnalysisResult.Health health,
        List<AnalysisResult.Symptom> symptoms,
        String executiveSummary,
        List<Differential> differential,
        String differentialNotes,
        String mainRecommendation,
        List<String> treatments,
        List<String> prevention,
        List<String> additionalInfoNeeded,
        List<SourceRef> bibliography,
        List<SourceStatus> externalSources,
        List<String> notices,
        String method) {

    public record Differential(String name, String type, String typeLabel, String causalAgent, String likelihood,
                               String status, String evidenceFor, String evidenceAgainst,
                               List<String> citations) { }
}
