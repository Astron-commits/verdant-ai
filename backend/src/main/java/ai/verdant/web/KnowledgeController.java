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

import ai.verdant.analysis.ObservationCatalog;
import ai.verdant.domain.Disease;
import ai.verdant.domain.Pest;
import ai.verdant.domain.Source;
import ai.verdant.domain.Species;
import ai.verdant.knowledge.KnowledgeRetrievalService;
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
    private final ObservationCatalog catalog;
    private final KnowledgeRetrievalService retrieval;

    public KnowledgeController(SpeciesRepository species, DiseaseRepository diseases, PestRepository pests,
                               SourceRepository sources, ObservationCatalog catalog,
                               KnowledgeRetrievalService retrieval) {
        this.catalog = catalog;
        this.retrieval = retrieval;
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

    /** Catálogo de la observación guiada (rasgos, síntomas, ubicaciones, contexto). */
    @GetMapping("/observation-catalog")
    public ObservationCatalog.Catalog observationCatalog() {
        return catalog.catalog();
    }

    public record SpeciesOption(long id, String commonName, String scientificName) { }

    /** Lista breve de especies para el selector "¿Sabes qué planta es?". */
    @GetMapping("/species-index")
    public List<SpeciesOption> speciesIndex() {
        return retrieval.allSpecies().stream()
                .map(s -> new SpeciesOption(s.id(), s.commonName(), s.scientificName())).toList();
    }

    public record AuditItem(String kind, String name, List<String> missing) { }

    public record Audit(long species, long diseases, long pests, long sources, int complete, List<AuditItem> incomplete,
                        List<String> unlinkedSources) { }

    /**
     * Auditoría de la base local: qué registros están incompletos y qué falta en cada uno.
     * Los registros incompletos se conservan; esta lista indica qué completar.
     */
    @GetMapping("/audit")
    public Audit audit() {
        List<AuditItem> items = new java.util.ArrayList<>();
        java.util.Set<String> usedSources = new java.util.HashSet<>();
        int complete = 0;
        for (Species s : species.findAll(Sort.by("scientificName"))) {
            List<String> m = new java.util.ArrayList<>();
            if (blank(s.getDescription())) m.add("descripción");
            if (blank(s.getLeaves())) m.add("hojas");
            if (blank(s.getFlowersFruits())) m.add("flores y frutos");
            if (blank(s.getGrowingConditions())) m.add("condiciones de cultivo");
            if (blank(s.getTraits())) m.add("rasgos para la clave de identificación");
            if (s.getSources().isEmpty()) m.add("fuentes");
            if (!s.isTaxonomyVerified()) m.add("verificación taxonómica con GBIF");
            s.getSources().forEach(src -> usedSources.add(src.getCode()));
            if (m.isEmpty()) complete++; else items.add(new AuditItem("ESPECIE", s.getScientificName(), m));
        }
        for (Disease d : diseases.findAll(Sort.by("name"))) {
            List<String> m = new java.util.ArrayList<>();
            if (blank(d.getSymptoms())) m.add("síntomas");
            if (blank(d.getKeywords())) m.add("palabras clave de síntomas");
            if (blank(d.getTreatment())) m.add("tratamiento");
            if (blank(d.getPrevention())) m.add("prevención");
            if (blank(d.getCausalAgent())) m.add("agente causal");
            if (d.getSources().isEmpty()) m.add("fuentes");
            if (d.getAffectedSpecies().isEmpty()) m.add("especies afectadas vinculadas (se trata como problema general)");
            d.getSources().forEach(src -> usedSources.add(src.getCode()));
            if (m.isEmpty()) complete++; else items.add(new AuditItem("ENFERMEDAD", d.getName(), m));
        }
        for (Pest p : pests.findAll(Sort.by("commonName"))) {
            List<String> m = new java.util.ArrayList<>();
            if (blank(p.getSymptoms())) m.add("síntomas");
            if (blank(p.getKeywords())) m.add("palabras clave de síntomas");
            if (blank(p.getControl())) m.add("control");
            if (p.getSources().isEmpty()) m.add("fuentes");
            p.getSources().forEach(src -> usedSources.add(src.getCode()));
            if (m.isEmpty()) complete++; else items.add(new AuditItem("PLAGA", p.getCommonName(), m));
        }
        List<String> unlinked = sources.findAll(Sort.by("code")).stream().map(Source::getCode)
                .filter(c -> !usedSources.contains(c)).toList();
        return new Audit(species.count(), diseases.count(), pests.count(), sources.count(), complete, items, unlinked);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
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
