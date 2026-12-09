package ai.verdant.ai.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Descripción visual estructurada producida por el proveedor de visión (Gemini).
 * Solo contiene observaciones: no es un diagnóstico.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VisualAnalysis(
        Boolean isPlant,
        ImageQuality imageQuality,
        List<Candidate> candidates,
        String distinguishingFeatures,
        Morphology morphology,
        List<ObservedSymptom> symptoms,
        HealthAssessment health,
        String summary,
        String provider) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ImageQuality(Boolean sufficient, List<String> issues, List<String> requestedPhotos) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(String commonName, String scientificName, String family, String genus,
                            Double confidence, List<String> keyFeatures) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Morphology(String leaves, String flowersOrFruits, String habit) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ObservedSymptom(String description, String location, String category,
                                  String severity, Integer imageIndex) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HealthAssessment(String status, String rationale, Double confidence) { }

    public List<Candidate> safeCandidates() {
        return candidates == null ? List.of() : candidates;
    }

    public List<ObservedSymptom> safeSymptoms() {
        return symptoms == null ? List.of() : symptoms;
    }

    public VisualAnalysis withProvider(String p) {
        return new VisualAnalysis(isPlant, imageQuality, candidates, distinguishingFeatures, morphology,
                symptoms, health, summary, p);
    }
}
