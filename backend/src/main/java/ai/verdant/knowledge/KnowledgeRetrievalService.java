package ai.verdant.knowledge;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import ai.verdant.domain.Disease;
import ai.verdant.domain.Pest;
import ai.verdant.domain.ProblemType;
import ai.verdant.domain.Species;
import ai.verdant.knowledge.KnowledgeSnapshots.ObservedSymptom;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemInfo;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemMatch;
import ai.verdant.knowledge.KnowledgeSnapshots.SourceInfo;
import ai.verdant.knowledge.KnowledgeSnapshots.SpeciesInfo;
import ai.verdant.repository.DiseaseRepository;
import ai.verdant.repository.PestRepository;
import ai.verdant.repository.SpeciesRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Recuperación desde la base de conocimiento local (prioridad 1) con un índice
 * en memoria (prioridad 2: caché) que se invalida al importar nuevos registros.
 */
@Service
public class KnowledgeRetrievalService {

    private final SpeciesRepository speciesRepo;
    private final DiseaseRepository diseaseRepo;
    private final PestRepository pestRepo;
    private final Cache<String, List<ProblemInfo>> problemIndex = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(30)).maximumSize(1).build();
    private final Cache<String, List<SpeciesInfo>> speciesIndex = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(30)).maximumSize(1).build();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    public KnowledgeRetrievalService(SpeciesRepository speciesRepo, DiseaseRepository diseaseRepo,
                                     PestRepository pestRepo) {
        this.speciesRepo = speciesRepo;
        this.diseaseRepo = diseaseRepo;
        this.pestRepo = pestRepo;
    }

    public record LocalKnowledge(Map<String, SpeciesInfo> speciesByCandidate, List<ProblemMatch> problems) {
        public Optional<SpeciesInfo> speciesFor(String scientificName) {
            if (scientificName == null) return Optional.empty();
            String key = scientificName.toLowerCase().trim();
            SpeciesInfo byCandidate = speciesByCandidate.get(key);
            if (byCandidate != null) return Optional.of(byCandidate);
            return speciesByCandidate.values().stream()
                    .filter(s -> s.scientificName().equalsIgnoreCase(scientificName.trim())).findFirst();
        }
    }

    public void invalidate() {
        problemIndex.invalidateAll();
        speciesIndex.invalidateAll();
    }

    /**
     * Recupera de la base local las fichas de las especies candidatas y los problemas
     * (enfermedades, plagas, condiciones) compatibles con los síntomas observados.
     */
    @Transactional(readOnly = true)
    public LocalKnowledge retrieve(List<SpeciesInfo> candidates, List<ObservedSymptom> symptoms) {
        Map<String, SpeciesInfo> species = new LinkedHashMap<>();
        Set<Long> speciesIds = new LinkedHashSet<>();
        Set<String> genera = new LinkedHashSet<>();
        for (SpeciesInfo c : candidates) {
            species.put(c.scientificName().toLowerCase().trim(), c);
            speciesIds.add(c.id());
            if (c.genus() != null && !c.genus().isBlank()) genera.add(TextMatcher.normalize(c.genus()));
        }
        return new LocalKnowledge(species, matchProblems(symptoms, speciesIds, genera));
    }

    /** Todas las especies de la base local (índice en memoria). */
    @Transactional(readOnly = true)
    public List<SpeciesInfo> allSpecies() {
        return speciesIndex.get("all", k -> speciesRepo.findAll().stream().map(KnowledgeRetrievalService::toInfo)
                .sorted(Comparator.comparing(SpeciesInfo::commonName)).toList());
    }

    public Optional<SpeciesInfo> speciesById(Long id) {
        if (id == null) return Optional.empty();
        return allSpecies().stream().filter(s -> s.id() == id).findFirst();
    }

    Optional<Species> findSpecies(String scientificName) {
        String name = scientificName.trim().replaceAll("\\s+", " ");
        Optional<Species> exact = speciesRepo.findByScientificNameIgnoreCase(name);
        if (exact.isPresent()) return exact;
        // Tolerar autores o variedades: "Solanum lycopersicum L." -> "Solanum lycopersicum"
        String[] parts = name.split(" ");
        if (parts.length >= 2) {
            Optional<Species> binomial = speciesRepo.findByScientificNameIgnoreCase(parts[0] + " " + parts[1]);
            if (binomial.isPresent()) return binomial;
        }
        // Fichas de nivel género (p. ej. "Rosa spp.") para cultivares e híbridos.
        return speciesRepo.findByScientificNameIgnoreCase(parts[0] + " spp.");
    }

    /** Puntúa cada problema registrado según su coincidencia con los síntomas observados. */
    public List<ProblemMatch> matchProblems(List<ObservedSymptom> symptoms, Set<Long> speciesIds,
                                            Set<String> genera) {
        if (symptoms.isEmpty()) return List.of();
        Set<String> observed = new LinkedHashSet<>();
        Set<ProblemType> hintedTypes = new LinkedHashSet<>();
        for (ObservedSymptom s : symptoms) {
            observed.addAll(TextMatcher.stems(s.description()));
            observed.addAll(TextMatcher.stems(s.location()));
            ProblemType t = ProblemType.parse(s.category());
            if (t != ProblemType.DESCONOCIDO) hintedTypes.add(t);
        }
        List<ProblemMatch> matches = new ArrayList<>();
        for (ProblemInfo p : problems()) {
            Set<String> kw = new LinkedHashSet<>();
            List<String> matchedTerms = new ArrayList<>();
            if (p.keywords() != null) {
                for (String k : p.keywords().split(",")) {
                    Set<String> kStems = TextMatcher.stems(k);
                    if (!kStems.isEmpty() && observed.containsAll(kStems)) {
                        matchedTerms.add(k.trim());
                        kw.addAll(kStems);
                    }
                }
            }
            Set<String> symptomStems = TextMatcher.stems(p.symptoms());
            int textHits = 0;
            for (String o : observed) if (symptomStems.contains(o) && !kw.contains(o)) textHits++;
            double score = matchedTerms.size() * 2.0 + textHits * 0.5;
            // Exige evidencia textual mínima: al menos una palabra clave o varias coincidencias.
            if (score < 1.5) continue;
            if (hintedTypes.contains(p.type())) score += 2.0;
            boolean linked = p.speciesIds().stream().anyMatch(speciesIds::contains)
                    || (p.hostsNote() != null && genera.stream().anyMatch(g -> TextMatcher.normalize(p.hostsNote()).contains(g)));
            if (linked) score += 2.5;
            // Si la especie está identificada y el problema es específico de otras especies, se penaliza.
            else if (!speciesIds.isEmpty() && !p.speciesIds().isEmpty()) score *= 0.4;
            if (score >= 3.0) matches.add(new ProblemMatch(p, score, matchedTerms, linked));
        }
        matches.sort(Comparator.comparingDouble(ProblemMatch::score).reversed());
        return matches.size() > 6 ? List.copyOf(matches.subList(0, 6)) : List.copyOf(matches);
    }

    @Transactional(readOnly = true)
    public List<ProblemInfo> problems() {
        return problemIndex.get("all", k -> loadProblems());
    }

    private List<ProblemInfo> loadProblems() {
        List<ProblemInfo> out = new ArrayList<>();
        for (Disease d : diseaseRepo.findAll()) {
            out.add(new ProblemInfo("D" + d.getId(), "ENFERMEDAD", d.getId(), d.getName(), d.getType(),
                    d.getCausalAgent(), d.getSymptoms(), d.getKeywords(), d.getHostsNote(),
                    d.getFavorableConditions(), d.getPrevention(), d.getTreatment(),
                    ids(d.getAffectedSpecies()), d.getSources().stream().map(SourceInfo::of).toList()));
        }
        for (Pest p : pestRepo.findAll()) {
            out.add(new ProblemInfo("P" + p.getId(), "PLAGA", p.getId(), p.getCommonName(), ProblemType.PLAGA,
                    p.getScientificName(), p.getSymptoms(), p.getKeywords(), p.getHostsNote(), null, null,
                    p.getControl(), ids(p.getAffectedSpecies()), p.getSources().stream().map(SourceInfo::of).toList()));
        }
        return List.copyOf(out);
    }

    private static Set<Long> ids(Set<Species> species) {
        Set<Long> ids = new LinkedHashSet<>();
        for (Species s : species) ids.add(s.getId());
        return ids;
    }

    public static SpeciesInfo toInfo(Species s) {
        return new SpeciesInfo(s.getId(), s.getScientificName(), s.getCommonName(), s.getOtherCommonNames(),
                s.getFamily(), s.getGenus(), s.getDescription(), s.getMorphology(), s.getLeaves(),
                s.getFlowersFruits(), s.getDistribution(), s.getGrowingConditions(), s.isTaxonomyVerified(),
                s.getGbifKey(), s.getSources().stream().map(SourceInfo::of).toList(), traits(s.getTraits()));
    }

    static Map<String, List<String>> traits(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return JSON.readValue(json, new TypeReference<Map<String, List<String>>>() { });
        } catch (RuntimeException e) {
            return Map.of();
        }
    }
}
