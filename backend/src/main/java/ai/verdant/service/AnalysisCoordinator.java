package ai.verdant.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.github.benmanes.caffeine.cache.Cache;

import ai.verdant.ai.AiProviderException;
import ai.verdant.ai.ReasoningEngine;
import ai.verdant.ai.VisionAnalyzer;
import ai.verdant.ai.model.ReasoningRequest;
import ai.verdant.ai.model.ReasoningResult;
import ai.verdant.ai.model.VisualAnalysis;
import ai.verdant.config.VerdantProperties;
import ai.verdant.domain.Analysis;
import ai.verdant.domain.HealthStatus;
import ai.verdant.image.ImageService;
import ai.verdant.image.PreparedImage;
import ai.verdant.knowledge.KnowledgeRetrievalService;
import ai.verdant.knowledge.KnowledgeRetrievalService.LocalKnowledge;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemMatch;
import ai.verdant.pdf.ReportPdfGenerator;
import ai.verdant.repository.AnalysisRepository;
import ai.verdant.search.ExternalSearchService;
import ai.verdant.service.model.AnalysisResult;
import ai.verdant.service.model.CompleteReport;
import ai.verdant.service.model.QuickReport;
import ai.verdant.service.model.SourceRef;
import tools.jackson.databind.ObjectMapper;

/**
 * Sistema de coordinación de VERDANT AI.
 *
 * <pre>
 * 1. Gemini analiza las fotografías (o se reutiliza el resultado en caché).
 * 2. Se identifican especies candidatas y síntomas observados.
 * 3. Se consulta la base de datos botánica local.
 * 4. (Informe completo) Se recupera información de fuentes especializadas (GBIF, POWO).
 * 5. DeepSeek organiza y analiza la información recuperada.
 * 6. Se genera la respuesta estructurada (y el PDF del informe completo).
 * </pre>
 */
@Service
public class AnalysisCoordinator {

    private static final Logger log = LoggerFactory.getLogger(AnalysisCoordinator.class);

    private final ImageService images;
    private final VisionAnalyzer vision;
    private final ReasoningEngine reasoning;
    private final KnowledgeRetrievalService knowledge;
    private final ExternalSearchService externalSearch;
    private final AnalysisRepository repo;
    private final ReportPdfGenerator pdf;
    private final ObjectMapper mapper;
    private final Cache<String, VisualAnalysis> visionCache;
    private final Cache<String, byte[]> photoCache;
    private final VerdantProperties props;

    public AnalysisCoordinator(ImageService images, VisionAnalyzer vision, ReasoningEngine reasoning,
                               KnowledgeRetrievalService knowledge, ExternalSearchService externalSearch,
                               AnalysisRepository repo, ReportPdfGenerator pdf, ObjectMapper mapper,
                               Cache<String, VisualAnalysis> visionCache, Cache<String, byte[]> photoCache,
                               VerdantProperties props) {
        this.images = images;
        this.vision = vision;
        this.reasoning = reasoning;
        this.knowledge = knowledge;
        this.externalSearch = externalSearch;
        this.repo = repo;
        this.pdf = pdf;
        this.mapper = mapper;
        this.visionCache = visionCache;
        this.photoCache = photoCache;
        this.props = props;
    }

    private boolean demo() {
        return props.ai().demoMode();
    }

    // ------------------------------------------------------------------ PLANTEAR

    public AnalysisResult analyze(List<MultipartFile> files, List<Integer> slots) {
        List<PreparedImage> prepared = images.prepare(files, slots);
        boolean demo = demo();
        List<String> notices = new ArrayList<>();
        Map<String, String> providers = new LinkedHashMap<>();

        VisualAnalysis v;
        String hash = ImageService.fingerprint(prepared);
        if (demo) {
            v = DemoVision.sample();
            notices.add("MODO DEMOSTRACIÓN: la observación visual es un ejemplo fijo y NO corresponde a tus "
                    + "fotografías. Configura GEMINI_API_KEY y desactiva VERDANT_DEMO_MODE para analizar tus fotos.");
        } else {
            if (!vision.isConfigured()) {
                throw new AiProviderException(vision.name(), AiProviderException.Kind.NOT_CONFIGURED,
                        "El análisis visual no está disponible: falta configurar GEMINI_API_KEY en el servidor. "
                                + "VERDANT AI no genera resultados sin analizar realmente las fotografías.");
            }
            VisualAnalysis cached = visionCache.getIfPresent(hash);
            if (cached != null) {
                v = cached;
                notices.add("Se reutilizó el análisis visual de estas mismas fotografías (caché).");
            } else {
                v = vision.analyze(prepared);
                visionCache.put(hash, v);
            }
        }
        providers.put("vision", v.provider());
        providers.put("knowledge", "Base local VERDANT");

        LocalKnowledge local = knowledge.retrieve(v);
        String id = UUID.randomUUID().toString();
        Instant now = Instant.now();
        AnalysisResult result = ResultAssembler.initial(id, now, demo, v, local, notices, providers);

        Analysis a = new Analysis();
        a.setId(id);
        a.setDemo(demo);
        a.setImageHash(hash);
        a.setVisionJson(mapper.writeValueAsString(v));
        a.setResultJson(mapper.writeValueAsString(result));
        a.setHealthStatus(HealthStatus.valueOf(result.health().status()));
        a.setSymptomsObserved(result.symptoms().stream().map(AnalysisResult.Symptom::description)
                .collect(Collectors.joining("\n")));
        if (result.identification() != null) {
            AnalysisResult.Candidate best = result.identification().candidates().get(0);
            a.setProposedIdentification(best.scientificName());
            a.setProposedCommonName(best.commonName());
            a.setConfidence(best.confidence());
        }
        a.setSourcesUsed(sourcesText(result.sources()));
        repo.save(a);
        // Solo la foto principal, en memoria y con caducidad, para incluirla en el PDF.
        photoCache.put(id, prepared.get(0).jpegBytes());
        return result;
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
        VisualAnalysis v = mapper.readValue(a.getVisionJson(), VisualAnalysis.class);
        LocalKnowledge local = knowledge.retrieve(v);
        ResultAssembler.EvidencePack pack = ResultAssembler.evidence(local, topName(r), List.of());
        List<String> notices = new ArrayList<>(baseNotices(r));
        ReasoningResult rr = null;
        if (reasoning.isConfigured()) {
            rr = reasoning.reason(request(ReasoningRequest.Depth.QUICK, v, pack));
        } else {
            notices.add("DeepSeek no está configurado (DEEPSEEK_API_KEY): las causas proceden únicamente de "
                    + "coincidencias con la base local y no de un razonamiento comparativo.");
        }
        QuickReport q = ResultAssembler.quick(r, rr, pack, notices);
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
        VisualAnalysis v = mapper.readValue(a.getVisionJson(), VisualAnalysis.class);
        LocalKnowledge local = knowledge.retrieve(v);

        List<String> plants = new ArrayList<>();
        v.safeCandidates().stream().filter(c -> c.scientificName() != null && !c.scientificName().isBlank())
                .sorted((x, y) -> Double.compare(ResultAssembler.conf(y.confidence()), ResultAssembler.conf(x.confidence())))
                .limit(2).forEach(c -> plants.add(c.scientificName().trim()));
        Set<String> agents = new LinkedHashSet<>();
        for (ProblemMatch m : local.problems().stream().limit(3).toList()) {
            String agent = m.problem().causalAgent();
            if (agent != null && agent.matches("^[A-Z][a-z]+ [a-z]+.*") && !agent.contains(",")) {
                agents.add(agent.split("\\s+")[0] + " " + agent.split("\\s+")[1]);
            }
        }
        ExternalSearchService.Outcome ext = externalSearch.search(plants, new ArrayList<>(agents));
        ResultAssembler.EvidencePack pack = ResultAssembler.evidence(local, topName(r), ext.evidence());

        List<String> notices = new ArrayList<>(baseNotices(r));
        if (ext.evidence().isEmpty()) {
            notices.add("No se obtuvo información de fuentes externas en este análisis; el informe se basa en la "
                    + "base de conocimiento local.");
        }
        ReasoningResult rr = null;
        if (reasoning.isConfigured()) {
            rr = reasoning.reason(request(ReasoningRequest.Depth.COMPLETE, v, pack));
        } else {
            notices.add("DeepSeek no está configurado (DEEPSEEK_API_KEY): el diagnóstico diferencial se ordenó por "
                    + "coincidencia de síntomas con la base local, sin razonamiento comparativo.");
        }
        CompleteReport c = ResultAssembler.complete(r, rr, pack, ext.statuses(), local, notices);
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

    private ReasoningRequest request(ReasoningRequest.Depth depth, VisualAnalysis v, ResultAssembler.EvidencePack pack) {
        return new ReasoningRequest(depth, v.safeCandidates().stream().limit(3).toList(), v.safeSymptoms(),
                v.health() == null ? null : v.health().status(), v.summary(), pack.knowledge(), pack.items());
    }

    private static List<String> baseNotices(AnalysisResult r) {
        List<String> n = new ArrayList<>();
        if (r.demo()) n.add("MODO DEMOSTRACIÓN: la observación visual es un ejemplo fijo, no un análisis de tus fotos.");
        if (r.identification() != null && r.identification().ambiguous()) {
            n.add("La identificación no es definitiva: hay varias especies compatibles.");
        }
        return n;
    }

    private static void requireCompleted(AnalysisResult r) {
        if (!AnalysisResult.COMPLETED.equals(r.status())) {
            throw new ReportNotReadyException("Este análisis necesita fotografías adicionales antes de generar un informe.");
        }
    }

    private static String topName(AnalysisResult r) {
        return r.identification().candidates().get(0).scientificName();
    }

    private Analysis load(String id) {
        if (id == null || !id.matches("[0-9a-f-]{36}")) throw new AnalysisNotFoundException(id);
        return repo.findById(id).orElseThrow(() -> new AnalysisNotFoundException(id));
    }

    private static String sourcesText(List<SourceRef> refs) {
        return refs.stream().map(s -> s.name() + " | " + s.url()).collect(Collectors.joining("\n"));
    }
}
