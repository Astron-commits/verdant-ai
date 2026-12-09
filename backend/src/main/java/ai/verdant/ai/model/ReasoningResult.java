package ai.verdant.ai.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ReasoningResult(
        String executiveSummary,
        String generalAssessment,
        String healthStatus,
        Double confidence,
        String speciesCharacteristics,
        List<Cause> causes,
        String differentialNotes,
        String mainRecommendation,
        List<String> treatments,
        List<String> prevention,
        List<String> additionalInfoNeeded,
        String provider) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Cause(String name, String type, String likelihood, String status,
                        String evidenceFor, String evidenceAgainst, List<String> sourceIds,
                        String knowledgeId) { }

    public ReasoningResult withProvider(String p) {
        return new ReasoningResult(executiveSummary, generalAssessment, healthStatus, confidence,
                speciesCharacteristics, causes, differentialNotes, mainRecommendation, treatments,
                prevention, additionalInfoNeeded, p);
    }
}
