package ai.verdant.service.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Resultado del análisis inicial (botón PLANTEAR), presentado en tarjetas. */
public record AnalysisResult(
        String analysisId,
        Instant createdAt,
        boolean demo,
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
        Map<String, String> providers) {

    public static final String COMPLETED = "COMPLETED";
    public static final String NEEDS_MORE_PHOTOS = "NEEDS_MORE_PHOTOS";
    public static final String NOT_A_PLANT = "NOT_A_PLANT";

    public record Identification(boolean ambiguous, String headline, List<Candidate> candidates,
                                 String distinguishingFeatures, Details details) { }

    public record Candidate(String commonName, String scientificName, String family, String genus,
                            double confidence, List<String> keyFeatures, boolean inKnowledgeBase, Long speciesId) { }

    public record Details(String description, String morphology, String leaves, String flowersFruits,
                          String distribution, String growingConditions, String observedLeaves,
                          String observedFlowersFruits, String observedHabit, boolean taxonomyVerified) { }

    public record Health(String status, String label, String rationale, Double confidence) { }

    public record Symptom(String description, String location, String category, String categoryLabel,
                          String severity) { }

    public record Cause(String name, String type, String typeLabel, String causalAgent, String likelihood,
                        String status, String evidence, String knowledgeId) { }
}
