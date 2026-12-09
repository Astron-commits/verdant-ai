package ai.verdant.service.model;

import java.time.Instant;
import java.util.List;

/** Informe rápido: respuesta concisa mostrada directamente en la página. */
public record QuickReport(
        String analysisId,
        Instant generatedAt,
        String identification,
        String scientificName,
        AnalysisResult.Health health,
        String summary,
        List<String> symptoms,
        List<AnalysisResult.Cause> causes,
        String mainRecommendation,
        List<SourceRef> sources,
        List<String> notices,
        String identificationStatus,
        String method) {
}
