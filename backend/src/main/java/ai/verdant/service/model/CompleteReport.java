package ai.verdant.service.model;

import java.time.Instant;
import java.util.List;

import ai.verdant.search.SourceStatus;

/** Informe completo: investigación con varias fuentes y diagnóstico diferencial. */
public record CompleteReport(
        String analysisId,
        Instant generatedAt,
        boolean demo,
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
        String reasoningProvider) {

    public record Differential(String name, String type, String typeLabel, String causalAgent, String likelihood,
                               String status, String evidenceFor, String evidenceAgainst,
                               List<String> citations) { }
}
