package ai.verdant.knowledge;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ai.verdant.domain.Disease;
import ai.verdant.domain.Pest;
import ai.verdant.domain.ProblemType;
import ai.verdant.domain.Source;
import ai.verdant.domain.SourceType;
import ai.verdant.domain.Species;
import ai.verdant.repository.DiseaseRepository;
import ai.verdant.repository.PestRepository;
import ai.verdant.repository.SourceRepository;
import ai.verdant.repository.SpeciesRepository;
import tools.jackson.databind.ObjectMapper;

/**
 * Incorpora registros a la base de conocimiento con verificación de duplicados
 * (por código, nombre científico o nombre, sin distinguir mayúsculas), registro
 * de fuentes y control de errores por registro (un registro inválido no detiene
 * el resto).
 */
@Service
public class KnowledgeImportService {

    private final SourceRepository sourceRepo;
    private final SpeciesRepository speciesRepo;
    private final DiseaseRepository diseaseRepo;
    private final PestRepository pestRepo;
    private final KnowledgeRetrievalService retrieval;
    private final ObjectMapper mapper;

    public KnowledgeImportService(SourceRepository sourceRepo, SpeciesRepository speciesRepo,
                                  DiseaseRepository diseaseRepo, PestRepository pestRepo,
                                  KnowledgeRetrievalService retrieval, ObjectMapper mapper) {
        this.mapper = mapper;
        this.sourceRepo = sourceRepo;
        this.speciesRepo = speciesRepo;
        this.diseaseRepo = diseaseRepo;
        this.pestRepo = pestRepo;
        this.retrieval = retrieval;
    }

    /**
     * @param overwrite si es true, actualiza registros existentes; si es false, los omite como duplicados.
     */
    @Transactional
    public ImportReport importBundle(KnowledgeBundle bundle, boolean overwrite) {
        ImportReport r = new ImportReport();
        if (bundle.sources() != null) bundle.sources().forEach(e -> safe(r, "fuente " + e.code(), () -> source(e, overwrite, r)));
        if (bundle.species() != null) bundle.species().forEach(e -> safe(r, "especie " + e.scientificName(), () -> species(e, overwrite, r)));
        if (bundle.diseases() != null) bundle.diseases().forEach(e -> safe(r, "enfermedad " + e.name(), () -> disease(e, overwrite, r)));
        if (bundle.pests() != null) bundle.pests().forEach(e -> safe(r, "plaga " + e.scientificName(), () -> pest(e, overwrite, r)));
        retrieval.invalidate();
        return r;
    }

    private void safe(ImportReport r, String label, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            r.errors.add(label + ": " + e.getMessage());
        }
    }

    private static String req(String v, String field) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException("falta el campo obligatorio '" + field + "'");
        return v.trim();
    }

    private void source(KnowledgeBundle.SourceEntry e, boolean overwrite, ImportReport r) {
        String code = req(e.code(), "code").toUpperCase();
        Optional<Source> existing = sourceRepo.findByCodeIgnoreCase(code);
        if (existing.isPresent() && !overwrite) { r.skippedDuplicates++; return; }
        Source s = existing.orElseGet(Source::new);
        s.setCode(code);
        s.setName(req(e.name(), "name"));
        String url = req(e.url(), "url");
        if (!url.startsWith("https://") && !url.startsWith("http://")) throw new IllegalArgumentException("URL inválida");
        s.setUrl(url);
        s.setSearchUrlTemplate(e.searchUrlTemplate());
        s.setSourceType(SourceType.valueOf(req(e.sourceType(), "sourceType")));
        s.setSpecialty(e.specialty());
        s.setReliability(e.reliability() == null ? 3 : Math.max(1, Math.min(5, e.reliability())));
        s.setApiConnector(Boolean.TRUE.equals(e.apiConnector()));
        s.setLastReviewed(e.lastReviewed() == null ? LocalDate.now() : e.lastReviewed());
        sourceRepo.save(s);
        if (existing.isPresent()) r.updated++; else r.created++;
    }

    private void species(KnowledgeBundle.SpeciesEntry e, boolean overwrite, ImportReport r) {
        String name = req(e.scientificName(), "scientificName").replaceAll("\\s+", " ");
        Optional<Species> existing = speciesRepo.findByScientificNameIgnoreCase(name);
        if (existing.isPresent() && !overwrite) {
            // No se sobrescribe nada, pero se completan campos que estaban vacíos (p. ej. rasgos nuevos).
            Species old = existing.get();
            if ((old.getTraits() == null || old.getTraits().isBlank()) && e.traits() != null && !e.traits().isEmpty()) {
                old.setTraits(mapper.writeValueAsString(e.traits()));
                speciesRepo.save(old);
                r.completed++;
            } else {
                r.skippedDuplicates++;
            }
            return;
        }
        Species s = existing.orElseGet(Species::new);
        s.setScientificName(name);
        s.setCommonName(req(e.commonName(), "commonName"));
        s.setOtherCommonNames(e.otherCommonNames());
        s.setFamily(req(e.family(), "family"));
        s.setGenus(req(e.genus(), "genus"));
        s.setDescription(e.description());
        s.setMorphology(e.morphology());
        s.setLeaves(e.leaves());
        s.setFlowersFruits(e.flowersFruits());
        s.setDistribution(e.distribution());
        s.setGrowingConditions(e.growingConditions());
        if (e.traits() != null && !e.traits().isEmpty()) s.setTraits(mapper.writeValueAsString(e.traits()));
        linkSources(s.getSources(), e.sources(), r, name);
        speciesRepo.save(s);
        if (existing.isPresent()) r.updated++; else r.created++;
    }

    private void disease(KnowledgeBundle.DiseaseEntry e, boolean overwrite, ImportReport r) {
        String name = req(e.name(), "name");
        Optional<Disease> existing = diseaseRepo.findByNameIgnoreCase(name);
        if (existing.isPresent() && !overwrite) { r.skippedDuplicates++; return; }
        Disease d = existing.orElseGet(Disease::new);
        d.setName(name);
        d.setType(ProblemType.valueOf(req(e.type(), "type")));
        d.setCausalAgent(e.causalAgent());
        d.setSymptoms(req(e.symptoms(), "symptoms"));
        d.setKeywords(e.keywords());
        d.setHostsNote(e.hostsNote());
        d.setFavorableConditions(e.favorableConditions());
        d.setPrevention(e.prevention());
        d.setTreatment(e.treatment());
        linkSpecies(d.getAffectedSpecies(), e.affectedSpecies(), r, name);
        linkSources(d.getSources(), e.sources(), r, name);
        diseaseRepo.save(d);
        if (existing.isPresent()) r.updated++; else r.created++;
    }

    private void pest(KnowledgeBundle.PestEntry e, boolean overwrite, ImportReport r) {
        String name = req(e.scientificName(), "scientificName");
        Optional<Pest> existing = pestRepo.findByScientificNameIgnoreCase(name);
        if (existing.isPresent() && !overwrite) { r.skippedDuplicates++; return; }
        Pest p = existing.orElseGet(Pest::new);
        p.setScientificName(name);
        p.setCommonName(req(e.commonName(), "commonName"));
        p.setSymptoms(req(e.symptoms(), "symptoms"));
        p.setKeywords(e.keywords());
        p.setHostsNote(e.hostsNote());
        p.setControl(e.control());
        linkSpecies(p.getAffectedSpecies(), e.affectedSpecies(), r, name);
        linkSources(p.getSources(), e.sources(), r, name);
        pestRepo.save(p);
        if (existing.isPresent()) r.updated++; else r.created++;
    }

    private void linkSources(Set<Source> target, List<String> codes, ImportReport r, String owner) {
        if (codes == null) return;
        target.clear();
        for (String c : codes) {
            sourceRepo.findByCodeIgnoreCase(c.trim()).ifPresentOrElse(target::add,
                    () -> r.warnings.add(owner + ": fuente desconocida '" + c + "' (regístrala primero)"));
        }
    }

    private void linkSpecies(Set<Species> target, List<String> names, ImportReport r, String owner) {
        if (names == null) return;
        target.clear();
        for (String n : names) {
            speciesRepo.findByScientificNameIgnoreCase(n.trim()).ifPresentOrElse(target::add,
                    () -> r.warnings.add(owner + ": especie no registrada '" + n + "'"));
        }
    }
}
