package ai.verdant.knowledge;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Formato de intercambio de la base de conocimiento (archivos JSON en
 * src/main/resources/knowledge o en el endpoint de importación).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KnowledgeBundle(List<SourceEntry> sources, List<SpeciesEntry> species, List<DiseaseEntry> diseases,
                              List<PestEntry> pests) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SourceEntry(String code, String name, String url, String searchUrlTemplate, String sourceType,
                              String specialty, Integer reliability, Boolean apiConnector, LocalDate lastReviewed) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SpeciesEntry(String scientificName, String commonName, String otherCommonNames, String family,
                               String genus, String description, String morphology, String leaves,
                               String flowersFruits, String distribution, String growingConditions,
                               List<String> sources, Map<String, List<String>> traits) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DiseaseEntry(String name, String type, String causalAgent, String symptoms, String keywords,
                               List<String> affectedSpecies, String hostsNote, String favorableConditions,
                               String prevention, String treatment, List<String> sources) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PestEntry(String commonName, String scientificName, List<String> affectedSpecies,
                            String hostsNote, String symptoms, String keywords, String control,
                            List<String> sources) { }
}
