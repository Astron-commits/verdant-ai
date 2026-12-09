package ai.verdant.web;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ai.verdant.domain.Disease;
import ai.verdant.domain.Pest;
import ai.verdant.domain.Source;
import ai.verdant.domain.Species;
import ai.verdant.repository.DiseaseRepository;
import ai.verdant.repository.PestRepository;
import ai.verdant.repository.SourceRepository;
import ai.verdant.repository.SpeciesRepository;
import ai.verdant.service.AnalysisNotFoundException;

/** Consulta pública (solo lectura) de la base botánica. */
@RestController
@RequestMapping("/api/knowledge")
@Transactional(readOnly = true)
public class KnowledgeController {

    private final SpeciesRepository species;
    private final DiseaseRepository diseases;
    private final PestRepository pests;
    private final SourceRepository sources;

    public KnowledgeController(SpeciesRepository species, DiseaseRepository diseases, PestRepository pests,
                               SourceRepository sources) {
        this.species = species;
        this.diseases = diseases;
        this.pests = pests;
        this.sources = sources;
    }

    public record SourceDto(String code, String name, String url, String type, String specialty, int reliability,
                            boolean apiConnector, String lastReviewed, String link) {
        static SourceDto of(Source s, String term) {
            return new SourceDto(s.getCode(), s.getName(), s.getUrl(), s.getSourceType().name(), s.getSpecialty(),
                    s.getReliability(), s.isApiConnector(),
                    s.getLastReviewed() == null ? null : s.getLastReviewed().toString(), s.searchLink(term));
        }
    }

    public record SpeciesDto(long id, String scientificName, String commonName, String otherCommonNames, String family,
                             String genus, String description, String morphology, String leaves, String flowersFruits,
                             String distribution, String growingConditions, boolean taxonomyVerified,
                             String verificationNote, Long gbifKey, List<SourceDto> sources, Instant updatedAt,
                             List<String> relatedProblems) { }

    public record ProblemDto(long id, String kind, String name, String scientificName, String type, String causalAgent,
                             String symptoms, String hostsNote, List<String> affectedSpecies,
                             String favorableConditions, String prevention, String treatment,
                             List<SourceDto> sources, Instant updatedAt) { }

    public record PageDto<T>(List<T> items, int page, int totalPages, long total) {
        static <E, T> PageDto<T> of(Page<E> p, List<T> items) {
            return new PageDto<>(items, p.getNumber(), p.getTotalPages(), p.getTotalElements());
        }
    }

    @GetMapping("/stats")
    public Map<String, Long> stats() {
        return Map.of("species", species.count(), "diseases", diseases.count(), "pests", pests.count(),
                "sources", sources.count());
    }

    @GetMapping("/species")
    public PageDto<SpeciesDto> species(@RequestParam(defaultValue = "") String q,
                                       @RequestParam(defaultValue = "0") int page) {
        Page<Species> p = species.search(clean(q), PageRequest.of(Math.max(0, page), 12, Sort.by("scientificName")));
        return PageDto.of(p, p.getContent().stream().map(s -> toDto(s, false)).toList());
    }

    @GetMapping("/species/{id}")
    public SpeciesDto speciesById(@PathVariable long id) {
        return species.findById(id).map(s -> toDto(s, true)).orElseThrow(() -> new AnalysisNotFoundException("species"));
    }

    @GetMapping("/diseases")
    public PageDto<ProblemDto> diseases(@RequestParam(defaultValue = "") String q,
                                        @RequestParam(defaultValue = "0") int page) {
        Page<Disease> p = diseases.search(clean(q), PageRequest.of(Math.max(0, page), 12, Sort.by("name")));
        return PageDto.of(p, p.getContent().stream().map(KnowledgeController::toDto).toList());
    }

    @GetMapping("/pests")
    public PageDto<ProblemDto> pests(@RequestParam(defaultValue = "") String q,
                                     @RequestParam(defaultValue = "0") int page) {
        Page<Pest> p = pests.search(clean(q), PageRequest.of(Math.max(0, page), 12, Sort.by("commonName")));
        return PageDto.of(p, p.getContent().stream().map(KnowledgeController::toDto).toList());
    }

    @GetMapping("/sources")
    public List<SourceDto> sources() {
        return sources.findAll(Sort.by(Sort.Direction.DESC, "reliability").and(Sort.by("name")))
                .stream().map(s -> SourceDto.of(s, null)).toList();
    }

    private static String clean(String q) {
        String t = q == null ? "" : q.trim();
        return t.length() > 80 ? t.substring(0, 80) : t;
    }

    private SpeciesDto toDto(Species s, boolean withRelated) {
        List<String> related = List.of();
        if (withRelated) {
            related = new java.util.ArrayList<>();
            for (Disease d : diseases.findByAffectedSpeciesIds(List.of(s.getId()))) related.add(d.getName());
            for (Pest p : pests.findByAffectedSpeciesIds(List.of(s.getId()))) related.add(p.getCommonName());
        }
        return new SpeciesDto(s.getId(), s.getScientificName(), s.getCommonName(), s.getOtherCommonNames(),
                s.getFamily(), s.getGenus(), s.getDescription(), s.getMorphology(), s.getLeaves(), s.getFlowersFruits(),
                s.getDistribution(), s.getGrowingConditions(), s.isTaxonomyVerified(), s.getVerificationNote(),
                s.getGbifKey(), s.getSources().stream().map(src -> SourceDto.of(src, s.getScientificName())).toList(),
                s.getUpdatedAt(), related);
    }

    private static ProblemDto toDto(Disease d) {
        String term = d.getCausalAgent() != null && !d.getCausalAgent().isBlank()
                ? d.getCausalAgent().replaceAll("\\(.*?\\)", "").split("[,;]")[0].trim() : d.getName();
        return new ProblemDto(d.getId(), "ENFERMEDAD", d.getName(), null, d.getType().name(), d.getCausalAgent(),
                d.getSymptoms(), d.getHostsNote(),
                d.getAffectedSpecies().stream().map(Species::getScientificName).toList(), d.getFavorableConditions(),
                d.getPrevention(), d.getTreatment(), d.getSources().stream().map(s -> SourceDto.of(s, term)).toList(),
                d.getUpdatedAt());
    }

    private static ProblemDto toDto(Pest p) {
        return new ProblemDto(p.getId(), "PLAGA", p.getCommonName(), p.getScientificName(), "PLAGA",
                p.getScientificName(), p.getSymptoms(), p.getHostsNote(),
                p.getAffectedSpecies().stream().map(Species::getScientificName).toList(), null, null, p.getControl(),
                p.getSources().stream().map(s -> SourceDto.of(s, p.getScientificName())).toList(), p.getUpdatedAt());
    }
}
