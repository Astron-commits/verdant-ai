package ai.verdant.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import ai.verdant.analysis.ImageFeatures;
import ai.verdant.analysis.Observation;
import ai.verdant.analysis.ObservationCatalog;
import ai.verdant.analysis.SpeciesKeyMatcher;
import ai.verdant.analysis.SpeciesKeyMatcher.KeyResult;
import ai.verdant.analysis.SpeciesKeyMatcher.SpeciesScore;
import ai.verdant.knowledge.KnowledgeRetrievalService;
import ai.verdant.knowledge.KnowledgeRetrievalService.LocalKnowledge;
import ai.verdant.knowledge.KnowledgeSnapshots.ObservedSymptom;
import ai.verdant.knowledge.KnowledgeSnapshots.SpeciesInfo;

/**
 * Motor de análisis local y determinista:
 * <pre>
 * 1. Rasgos de imagen (color, nitidez, luz) ya calculados por ImageFeatureExtractor.
 * 2. Clave de identificación: rasgos observados vs. rasgos de cada ficha de la base local.
 * 3. Síntomas indicados (con los mismos términos que las fichas) vs. enfermedades y plagas registradas.
 * </pre>
 * Mismo resultado para la misma entrada: los informes se regeneran a partir de la entrada guardada.
 */
@Component
public class LocalAnalysisEngine {

    /** Resultado intermedio con todo lo necesario para construir respuestas e informes. */
    public record Evaluation(Observation observation, List<ImageFeatures> images, KeyResult key,
                             List<SpeciesInfo> kbCandidates, LocalKnowledge local,
                             Map<String, Set<String>> termsBySymptom) {

        public SpeciesInfo topSpecies() {
            return kbCandidates.isEmpty() ? null : kbCandidates.get(0);
        }

        public boolean identified() {
            return key.status() == SpeciesKeyMatcher.Status.CONFIRMADA || key.status() == SpeciesKeyMatcher.Status.PROBABLE;
        }
    }

    private final ObservationCatalog catalog;
    private final SpeciesKeyMatcher keyMatcher;
    private final KnowledgeRetrievalService knowledge;

    public LocalAnalysisEngine(ObservationCatalog catalog, SpeciesKeyMatcher keyMatcher,
                               KnowledgeRetrievalService knowledge) {
        this.catalog = catalog;
        this.keyMatcher = keyMatcher;
        this.knowledge = knowledge;
    }

    public Evaluation evaluate(AnalysisInput input) {
        Observation obs = input.observation() == null ? Observation.empty() : input.observation().sanitized(catalog);
        KeyResult key = keyMatcher.identify(obs, knowledge.allSpecies());
        List<SpeciesInfo> candidates = new ArrayList<>();
        // Solo se vinculan problemas a especies cuando hay identificación (confirmada, probable o incierta).
        for (SpeciesScore sc : key.candidates()) candidates.add(sc.species());

        List<ObservedSymptom> observed = new ArrayList<>();
        Map<String, Set<String>> termsBySymptom = new LinkedHashMap<>();
        List<String> locationTerms = new ArrayList<>();
        List<String> locationLabels = new ArrayList<>();
        for (String code : obs.locations()) {
            catalog.location(code).ifPresent(l -> {
                locationTerms.addAll(l.terms());
                locationLabels.add(l.label().toLowerCase());
            });
        }
        String location = String.join(", ", locationLabels);
        for (String code : obs.symptoms()) {
            catalog.symptom(code).ifPresent(item -> {
                termsBySymptom.put(item.code(), new LinkedHashSet<>(item.terms()));
                observed.add(new ObservedSymptom(item.label() + ". " + String.join(", ", item.terms()),
                        location, item.category()));
            });
        }
        if (!observed.isEmpty()) {
            List<String> extra = new ArrayList<>(locationTerms);
            for (String code : obs.context()) catalog.context(code).ifPresent(c -> extra.addAll(c.terms()));
            if (!extra.isEmpty()) observed.add(new ObservedSymptom(String.join(", ", extra), null, null));
        }
        LocalKnowledge local = knowledge.retrieve(candidates, observed);
        return new Evaluation(obs, input.images() == null ? List.of() : input.images(), key, candidates, local,
                termsBySymptom);
    }

    public ObservationCatalog catalog() {
        return catalog;
    }
}
