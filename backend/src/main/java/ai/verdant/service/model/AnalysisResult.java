package ai.verdant.service.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import ai.verdant.analysis.ImageFeatures;

/** Resultado del análisis inicial (botón PLANTEAR), presentado en tarjetas. */
public record AnalysisResult(
        String analysisId,
        Instant createdAt,
        String status,
        String message,
        Identification identification,
        Health health,
        List<Symptom> symptoms,
        List<Cause> causes,
        String mainRecommendation,
        List<String> recommendations,
        List<String> additionalInfoNeeded,
        List<String> requestedPhotos,
        List<SourceRef> sources,
        List<String> notices,
        List<ImageFeatures> imageAnalysis,
        List<String> suggestedChecks,
        Map<String, String> method) {

    public static final String COMPLETED = "COMPLETED";
    public static final String NEEDS_MORE_PHOTOS = "NEEDS_MORE_PHOTOS";

    /**
     * @param status      CONFIRMADA, PROBABLE, INCIERTA o INSUFICIENTE
     * @param explanation por qué se asigna ese estado
     * @param ambiguous   true si hay varias especies compatibles o no hay identificación
     */
    public record Identification(String status, String statusLabel, String explanation, boolean ambiguous,
                                 String headline, List<Candidate> candidates, String distinguishingFeatures,
                                 Details details) { }

    /**
     * @param confidence  compatibilidad (0-1): proporción de rasgos comparables que coinciden con la ficha
     * @param keyFeatures rasgos indicados que coinciden con la ficha
     * @param conflicts   rasgos indicados que contradicen la ficha
     */
    public record Candidate(String commonName, String scientificName, String family, String genus,
                            double confidence, List<String> keyFeatures, List<String> conflicts,
                            boolean inKnowledgeBase, Long speciesId, boolean declared) { }

    public record Details(String description, String morphology, String leaves, String flowersFruits,
                          String distribution, String growingConditions, String observedLeaves,
                          String observedFlowersFruits, String observedHabit, boolean taxonomyVerified) { }

    public record Health(String status, String label, String rationale, Double confidence) { }

    /** @param origin REPORTADO (indicado por el usuario) o INDICIO_IMAGEN (medido en la foto, sin confirmar) */
    public record Symptom(String description, String location, String category, String categoryLabel,
                          String severity, String origin) { }

    /**
     * @param status    SOSPECHADA (varios síntomas indicados coinciden y la especie es hospedante) o HIPOTESIS
     * @param toConfirm qué comprobar para confirmarla o descartarla
     */
    public record Cause(String name, String type, String typeLabel, String causalAgent, String likelihood,
                        String status, String evidence, String knowledgeId, String toConfirm) { }
}
