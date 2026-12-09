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
     * @param status      PROBABLE, INCIERTA o INSUFICIENTE (el análisis automático nunca confirma)
     * @param explanation por qué se asigna ese estado
     * @param ambiguous   true si hay varias especies compatibles o no hay identificación
     */
    public record Identification(String status, String statusLabel, String explanation, boolean ambiguous,
                                 String headline, List<Candidate> candidates, String distinguishingFeatures,
                                 Details details) { }

    /**
     * @param confidence  coincidencia visual (0-1) calculada a partir de los modelos de reconocimiento
     * @param keyFeatures evidencias de cada modelo (qué asignó y en qué foto)
     * @param conflicts   contradicciones detectadas
     * @param declared    siempre false: el usuario ya no declara la especie
     * @param source      modelos que proponen la especie (Pl@ntNet, MobileCLIP, modelo de hojas)
     */
    public record Candidate(String commonName, String scientificName, String family, String genus,
                            double confidence, List<String> keyFeatures, List<String> conflicts,
                            boolean inKnowledgeBase, Long speciesId, boolean declared, String source) { }

    public record Details(String description, String morphology, String leaves, String flowersFruits,
                          String distribution, String growingConditions, String observedLeaves,
                          String observedFlowersFruits, String observedHabit, boolean taxonomyVerified) { }

    public record Health(String status, String label, String rationale, Double confidence) { }

    /** @param origin DETECTADO_MODELO (modelo de hojas) o INDICIO_IMAGEN (medido en el color de la foto, sin confirmar) */
    public record Symptom(String description, String location, String category, String categoryLabel,
                          String severity, String origin) { }

    /**
     * @param status    SOSPECHADA (el modelo de hojas reconoce el patrón con alta confianza) o HIPOTESIS (signos de color)
     * @param toConfirm qué comprobar para confirmarla o descartarla
     */
    public record Cause(String name, String type, String typeLabel, String causalAgent, String likelihood,
                        String status, String evidence, String knowledgeId, String toConfirm) { }
}
