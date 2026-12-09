package ai.verdant.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.github.benmanes.caffeine.cache.Cache;

import ai.verdant.analysis.ImageFeatureExtractor;
import ai.verdant.analysis.ImageFeatures;
import ai.verdant.analysis.Observation;
import ai.verdant.analysis.ObservationCatalog;
import ai.verdant.config.VerdantProperties;
import ai.verdant.domain.Analysis;
import ai.verdant.domain.HealthStatus;
import ai.verdant.image.ImageService;
import ai.verdant.image.PreparedImage;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemMatch;
import ai.verdant.pdf.ReportPdfGenerator;
import ai.verdant.repository.AnalysisRepository;
import ai.verdant.search.ExternalSearchService;
import ai.verdant.service.LocalAnalysisEngine.Evaluation;
import ai.verdant.service.model.AnalysisResult;
import ai.verdant.service.model.CompleteReport;
import ai.verdant.service.model.QuickReport;
import ai.verdant.service.model.SourceRef;
import tools.jackson.databind.ObjectMapper;

/**
 * Coordinación del análisis de VERDANT AI (sin servicios de inteligencia artificial externos).
 *
 * <pre>
 * 1. Se validan y normalizan las fotografías (solo en memoria).
 * 2. Se calculan rasgos de imagen locales: vegetación, amarilleo, zonas oscuras o blanquecinas, nitidez y luz.
 * 3. Clave de identificación: rasgos indicados por el usuario vs. fichas de la base botánica.
 * 4. Síntomas indicados vs. enfermedades y plagas registradas (con sus fuentes).
 * 5. Estado de salud, causas (sospechada / hipótesis) y recomendaciones de las fichas.
 * 6. (Informe completo) Consulta de fuentes especializadas (GBIF, POWO) y PDF.
 * </pre>
 */
@Service
public class AnalysisCoordinator {

    private static final Logger log = LoggerFactory.getLogger(AnalysisCoordinator.class);

    private final ImageService images;
    private final ImageFeatureExtractor features;
    private final LocalAnalysisEngine engine;
    private final ObservationCatalog catalog;
    private final ExternalSearchService externalSearch;
    private final AnalysisRepository repo;
    private final ReportPdfGenerator pdf;
    private final ObjectMapper mapper;
    private final Cache<String, byte[]> photoCache;
    private final Semaphore slots;
    private final int maxPerDay;
    private final AtomicInteger today = new AtomicInteger();
    private volatile LocalDate day = LocalDate.now(ZoneOffset.UTC);

    public AnalysisCoordinator(ImageService images, ImageFeatureExtractor features, LocalAnalysisEngine engine,
                               ExternalSearchService externalSearch, AnalysisRepository repo, ReportPdfGenerator pdf,
                               ObjectMapper mapper, Cache<String, byte[]> photoCache, VerdantProperties props) {
        this.images = images;
        this.features = features;
        this.engine = engine;
        this.catalog = engine.catalog();
        this.externalSearch = externalSearch;
        this.repo = repo;
        this.pdf = pdf;
        this.mapper = mapper;
        this.photoCache = photoCache;
        this.slots = new Semaphore(Math.max(1, props.analysis().maxConcurrent()));
        this.maxPerDay = props.analysis().maxPerDay();
    }

    // ------------------------------------------------------------------ PLANTEAR

    public AnalysisResult analyze(List<MultipartFile> files, List<Integer> slotNumbers, String observationJson) {
        Observation observation = parseObservation(observationJson);
        countDaily();
        boolean acquired;
        try {
            acquired = slots.tryAcquire(15, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            acquired = false;
        }
        if (!acquired) {
            throw new ServiceBusyException("El servidor está procesando otros análisis. Inténtalo de nuevo en unos segundos.");
        }
        try {
            List<PreparedImage> prepared = images.prepare(files, slotNumbers);
            List<ImageFeatures> imageFeatures = features.extract(prepared);
            AnalysisInput input = new AnalysisInput(observation, imageFeatures);
            Evaluation ev = engine.evaluate(input);
            String id = UUID.randomUUID().toString();
            AnalysisResult result = ResultAssembler.initial(id, Instant.now(), ev, catalog);

            Analysis a = new Analysis();
            a.setId(id);
            a.setImageHash(ImageService.fingerprint(prepared));
            a.setInputJson(mapper.writeValueAsString(new AnalysisInput(ev.observation(), imageFeatures)));
            a.setResultJson(mapper.writeValueAsString(result));
            a.setHealthStatus(HealthStatus.valueOf(result.health().status()));
            a.setSymptomsObserved(result.symptoms().stream().map(AnalysisResult.Symptom::description)
                    .collect(Collectors.joining("\n")));
            if (result.identification() != null && !result.identification().candidates().isEmpty()) {
                AnalysisResult.Candidate best = result.identification().candidates().get(0);
                a.setProposedIdentification(best.scientificName());
                a.setProposedCommonName(best.commonName());
                a.setConfidence(best.confidence());
            }
            a.setSourcesUsed(sourcesText(result.sources()));
            repo.save(a);
            // Solo la foto principal, en memoria y con caducidad, para incluirla en el PDF. Nunca va al disco.
            photoCache.put(id, prepared.get(0).jpegBytes());
            return result;
        } finally {
            slots.release();
        }
    }

    private Observation parseObservation(String json) {
        if (json == null || json.isBlank()) return Observation.empty();
        if (json.length() > 8_000) throw new IllegalArgumentException("Observación demasiado larga");
        try {
            return mapper.readValue(json, Observation.class).sanitized(catalog);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Observación no válida");
        }
    }

    /** Tope global diario: protege el servidor gratuito frente a uso abusivo. */
    private void countDaily() {
        LocalDate now = LocalDate.now(ZoneOffset.UTC);
        if (!now.equals(day)) {
            synchronized (this) {
                if (!now.equals(day)) {
                    day = now;
                    today.set(0);
                }
            }
        }
        if (today.incrementAndGet() > maxPerDay) {
            throw new ServiceBusyException("Se alcanzó el número máximo de análisis diarios del servicio. "
                    + "Vuelve a intentarlo mañana.");
        }
    }

    public AnalysisResult get(String id) {
        return mapper.readValue(load(id).getResultJson(), AnalysisResult.class);
    }

    // ------------------------------------------------------------------ INFORME RÁPIDO

    public QuickReport quick(String id) {
        Analysis a = load(id);
        if (a.getQuickReportJson() != null) return mapper.readValue(a.getQuickReportJson(), QuickReport.class);
        AnalysisResult r = mapper.readValue(a.getResultJson(), AnalysisResult.class);
        requireCompleted(r);
        QuickReport q = ResultAssembler.quick(r, new ArrayList<>(r.notices()));
        a.setQuickReportJson(mapper.writeValueAsString(q));
        repo.save(a);
        return q;
    }

    // ------------------------------------------------------------------ INFORME COMPLETO

    public CompleteReport complete(String id) {
        Analysis a = load(id);
        if (a.getCompleteReportJson() != null) return mapper.readValue(a.getCompleteReportJson(), CompleteReport.class);
        AnalysisResult r = mapper.readValue(a.getResultJson(), AnalysisResult.class);
        requireCompleted(r);
        Evaluation ev = engine.evaluate(mapper.readValue(a.getInputJson(), AnalysisInput.class));

        List<String> plants = new ArrayList<>();
        ev.kbCandidates().stream().limit(2).forEach(s -> plants.add(s.scientificName().replace(" spp.", "")));
        Set<String> agents = new LinkedHashSet<>();
        for (ProblemMatch m : ev.local().problems().stream().limit(3).toList()) {
            String agent = m.problem().causalAgent();
            if (agent != null && agent.matches("^[A-Z][a-z]+ [a-z]+.*") && !agent.contains(",")) {
                agents.add(agent.split("\\s+")[0] + " " + agent.split("\\s+")[1]);
            }
        }
        ExternalSearchService.Outcome ext = externalSearch.search(plants, new ArrayList<>(agents));
        ResultAssembler.EvidencePack pack = ResultAssembler.evidence(ev, ext.evidence());

        List<String> notices = new ArrayList<>(r.notices());
        if (ext.evidence().isEmpty() && (!plants.isEmpty() || !agents.isEmpty())) {
            notices.add("No se obtuvo información de fuentes externas en este análisis; el informe se basa en la "
                    + "base de conocimiento local.");
        }
        CompleteReport c = ResultAssembler.complete(r, ev, pack, ext.statuses(), notices);
        a.setCompleteReportJson(mapper.writeValueAsString(c));
        a.setSourcesUsed(sourcesText(c.bibliography()));
        repo.save(a);
        return c;
    }

    public byte[] pdf(String id) {
        Analysis a = load(id);
        if (a.getCompleteReportJson() == null) {
            throw new ReportNotReadyException("Primero genera el informe completo para poder descargar el PDF.");
        }
        CompleteReport c = mapper.readValue(a.getCompleteReportJson(), CompleteReport.class);
        return pdf.generate(c, photoCache.getIfPresent(id));
    }

    // ------------------------------------------------------------------ utilidades

    private static void requireCompleted(AnalysisResult r) {
        if (!AnalysisResult.COMPLETED.equals(r.status())) {
            throw new ReportNotReadyException("Este análisis necesita fotografías adicionales antes de generar un informe.");
        }
    }

    private Analysis load(String id) {
        if (id == null || !id.matches("[0-9a-f-]{36}")) throw new AnalysisNotFoundException(id);
        return repo.findById(id).orElseThrow(() -> new AnalysisNotFoundException(id));
    }

    private static String sourcesText(List<SourceRef> refs) {
        return refs.stream().map(s -> s.name() + " | " + s.url()).collect(Collectors.joining("\n"));
    }
}
