package ai.verdant.knowledge;

import java.util.List;
import java.util.Map;
import java.util.Set;

import ai.verdant.domain.ProblemType;
import ai.verdant.domain.Source;

/** Vistas inmutables de los registros de la base local, seguras fuera de transacción. */
public final class KnowledgeSnapshots {

    private KnowledgeSnapshots() { }

    public record SourceInfo(String code, String name, String url, String searchUrlTemplate, String type,
                             int reliability) {
        public static SourceInfo of(Source s) {
            return new SourceInfo(s.getCode(), s.getName(), s.getUrl(), s.getSearchUrlTemplate(),
                    s.getSourceType().name(), s.getReliability());
        }

        public String searchLink(String term) {
            if (searchUrlTemplate == null || searchUrlTemplate.isBlank() || term == null) return url;
            return searchUrlTemplate.replace("{q}",
                    java.net.URLEncoder.encode(term, java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    public record SpeciesInfo(long id, String scientificName, String commonName, String otherCommonNames,
                              String family, String genus, String description, String morphology, String leaves,
                              String flowersFruits, String distribution, String growingConditions,
                              boolean taxonomyVerified, Long gbifKey, List<SourceInfo> sources,
                              Map<String, List<String>> traits) { }

    /** Síntoma observado expresado en texto, con su ubicación y categoría orientativa. */
    public record ObservedSymptom(String description, String location, String category) { }

    /** Enfermedad, condición o plaga, en un formato común para la recuperación. */
    public record ProblemInfo(String id, String kind, long dbId, String name, ProblemType type, String causalAgent,
                              String symptoms, String keywords, String hostsNote, String favorableConditions,
                              String prevention, String treatment, Set<Long> speciesIds, List<SourceInfo> sources) { }

    public record ProblemMatch(ProblemInfo problem, double score, List<String> matchedTerms,
                               boolean linkedToSpecies) { }
}
