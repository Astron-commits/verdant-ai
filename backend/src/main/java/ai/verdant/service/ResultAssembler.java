package ai.verdant.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import ai.verdant.ai.model.ReasoningRequest;
import ai.verdant.ai.model.ReasoningResult;
import ai.verdant.ai.model.VisualAnalysis;
import ai.verdant.domain.HealthStatus;
import ai.verdant.domain.ProblemType;
import ai.verdant.knowledge.KnowledgeRetrievalService.LocalKnowledge;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemMatch;
import ai.verdant.knowledge.KnowledgeSnapshots.SourceInfo;
import ai.verdant.knowledge.KnowledgeSnapshots.SpeciesInfo;
import ai.verdant.search.Evidence;
import ai.verdant.search.SourceStatus;
import ai.verdant.service.model.AnalysisResult;
import ai.verdant.service.model.CompleteReport;
import ai.verdant.service.model.QuickReport;
import ai.verdant.service.model.SourceRef;

/** Construye las respuestas finales a partir de visión, base local, evidencias y razonamiento. */
final class ResultAssembler {

    static final double AMBIGUITY_THRESHOLD = 0.70;
    static final double AMBIGUITY_GAP = 0.15;
    static final double MIN_IDENTIFICATION_CONFIDENCE = 0.30;

    private ResultAssembler() { }

    // ---------------------------------------------------------------- análisis inicial

    static AnalysisResult initial(String id, Instant createdAt, boolean demo, VisualAnalysis v, LocalKnowledge local,
                                  List<String> notices, Map<String, String> providers) {
        List<String> requested = v.imageQuality() != null && v.imageQuality().requestedPhotos() != null
                ? clean(v.imageQuality().requestedPhotos()) : new ArrayList<>();
        List<VisualAnalysis.Candidate> sorted = new ArrayList<>(v.safeCandidates().stream()
                .filter(c -> c.scientificName() != null && !c.scientificName().isBlank()).toList());
        sorted.sort(Comparator.comparingDouble((VisualAnalysis.Candidate c) -> conf(c.confidence())).reversed());
        if (sorted.size() > 3) sorted = new ArrayList<>(sorted.subList(0, 3));

        if (Boolean.FALSE.equals(v.isPlant())) {
            return new AnalysisResult(id, createdAt, demo, AnalysisResult.NOT_A_PLANT,
                    "Las fotografías no parecen mostrar una planta. Sube imágenes donde la planta sea el sujeto principal.",
                    null, health(HealthStatus.INDETERMINADO, "No se detectó una planta.", null), List.of(), List.of(),
                    null, List.of(), List.of(), requested, List.of(), notices, providers);
        }
        boolean insufficient = (v.imageQuality() != null && Boolean.FALSE.equals(v.imageQuality().sufficient()))
                || sorted.isEmpty() || conf(sorted.get(0).confidence()) < MIN_IDENTIFICATION_CONFIDENCE;
        if (insufficient) {
            List<String> issues = v.imageQuality() != null && v.imageQuality().issues() != null
                    ? clean(v.imageQuality().issues()) : List.of();
            if (requested.isEmpty()) {
                requested.add("Una fotografía nítida de la planta completa con buena luz natural");
                requested.add("Un primer plano del haz y el envés de una hoja");
            }
            String msg = "Las fotografías no permiten una identificación fiable"
                    + (issues.isEmpty() ? "." : ": " + String.join("; ", issues) + ".")
                    + " Para no darte un resultado inventado, te pedimos fotografías adicionales.";
            return new AnalysisResult(id, createdAt, demo, AnalysisResult.NEEDS_MORE_PHOTOS, msg, null,
                    health(HealthStatus.INDETERMINADO, "Información visual insuficiente.", null),
                    symptoms(v), List.of(), "Toma las fotografías adicionales solicitadas y repite el análisis.",
                    List.of(), List.of(), requested, List.of(), notices, providers);
        }

        AnalysisResult.Identification identification = identification(v, sorted, local);
        HealthStatus hs = HealthStatus.parse(v.health() == null ? null : v.health().status());
        AnalysisResult.Health health = health(hs, v.health() == null ? null : v.health().rationale(),
                v.health() == null ? null : v.health().confidence());
        List<AnalysisResult.Cause> causes = causesFromMatches(local.problems());
        List<String> recommendations = new ArrayList<>();
        String main = mainRecommendationFallback(hs, local.problems(), requested);
        if (!local.problems().isEmpty()) {
            ProblemMatch m = local.problems().get(0);
            String first = firstSentence(m.problem().treatment());
            if (first != null) recommendations.add("Si se confirma " + m.problem().name().toLowerCase() + ": " + first);
            String prev = firstSentence(m.problem().prevention());
            if (prev != null) recommendations.add("Prevención: " + prev);
        }
        if (!causes.isEmpty()) {
            recommendations.add("Aísla la planta de otras cercanas hasta aclarar la causa y retira las hojas muy dañadas.");
        }
        if (hs == HealthStatus.BUENA && recommendations.isEmpty()) {
            recommendations.add("Mantén el riego, la luz y la fertilización adecuados para la especie.");
            recommendations.add("Revisa la planta cada semana, incluido el envés de las hojas.");
        }
        List<String> info = new ArrayList<>();
        if (!causes.isEmpty()) {
            info.add("Un primer plano del envés de las hojas afectadas ayudaría a distinguir hongos, bacterias o plagas.");
            info.add("Indicar el riego reciente, la exposición al sol y si los síntomas avanzan ayudaría a confirmar la causa.");
        }
        String message = identification.ambiguous()
                ? "Estas son las especies más compatibles con las fotografías."
                : "Análisis visual completado. Elige el tipo de informe que necesitas.";
        return new AnalysisResult(id, createdAt, demo, AnalysisResult.COMPLETED, message, identification, health,
                symptoms(v), causes, main, recommendations, info, requested, localSources(identification, local),
                notices, providers);
    }

    private static AnalysisResult.Identification identification(VisualAnalysis v, List<VisualAnalysis.Candidate> sorted,
                                                                LocalKnowledge local) {
        List<AnalysisResult.Candidate> candidates = new ArrayList<>();
        for (VisualAnalysis.Candidate c : sorted) {
            Optional<SpeciesInfo> s = local.speciesFor(c.scientificName());
            // Se conserva el nombre propuesto; si la ficha local es de nivel género (p. ej. "Rosa spp."),
            // el nombre común de la ficha no se impone sobre el de la especie concreta.
            boolean exact = s.map(x -> x.scientificName().equalsIgnoreCase(c.scientificName().trim())).orElse(false);
            candidates.add(new AnalysisResult.Candidate(
                    exact ? s.get().commonName() : nz(c.commonName(), s.map(SpeciesInfo::commonName)
                            .orElse("Nombre común no determinado")),
                    c.scientificName().trim(),
                    s.map(SpeciesInfo::family).orElse(nz(c.family(), "No determinada")),
                    s.map(SpeciesInfo::genus).orElse(nz(c.genus(), firstWord(c.scientificName()))),
                    round(conf(c.confidence())), c.keyFeatures() == null ? List.of() : clean(c.keyFeatures()),
                    s.isPresent(), s.map(SpeciesInfo::id).orElse(null)));
        }
        double top = candidates.get(0).confidence();
        boolean ambiguous = top < AMBIGUITY_THRESHOLD
                || (candidates.size() > 1 && top - candidates.get(1).confidence() < AMBIGUITY_GAP);
        AnalysisResult.Candidate best = candidates.get(0);
        String headline = ambiguous
                ? "Estas son las especies más compatibles con las fotografías."
                : "Identificación más probable: " + best.commonName() + " (" + best.scientificName() + ")";
        VisualAnalysis.Morphology m = v.morphology();
        Optional<SpeciesInfo> s = local.speciesFor(sorted.get(0).scientificName());
        AnalysisResult.Details details = new AnalysisResult.Details(
                s.map(SpeciesInfo::description).orElse(null),
                s.map(SpeciesInfo::morphology).orElse(null),
                s.map(SpeciesInfo::leaves).orElse(null),
                s.map(SpeciesInfo::flowersFruits).orElse(null),
                s.map(SpeciesInfo::distribution).orElse(null),
                s.map(SpeciesInfo::growingConditions).orElse(null),
                m == null ? null : m.leaves(), m == null ? null : m.flowersOrFruits(), m == null ? null : m.habit(),
                s.map(SpeciesInfo::taxonomyVerified).orElse(false));
        return new AnalysisResult.Identification(ambiguous, headline, candidates, v.distinguishingFeatures(), details);
    }

    static List<AnalysisResult.Symptom> symptoms(VisualAnalysis v) {
        List<AnalysisResult.Symptom> out = new ArrayList<>();
        for (VisualAnalysis.ObservedSymptom s : v.safeSymptoms()) {
            if (s.description() == null || s.description().isBlank()) continue;
            ProblemType t = ProblemType.parse(s.category());
            out.add(new AnalysisResult.Symptom(s.description(), s.location(), t.name(),
                    t == ProblemType.DESCONOCIDO ? "Origen aún no determinado" : "Sugiere: " + t.label().toLowerCase(),
                    s.severity()));
        }
        return out;
    }

    static List<AnalysisResult.Cause> causesFromMatches(List<ProblemMatch> matches) {
        List<AnalysisResult.Cause> out = new ArrayList<>();
        for (ProblemMatch m : matches.stream().limit(4).toList()) {
            String evidence = "Coincidencia con la base local VERDANT"
                    + (m.matchedTerms().isEmpty() ? "" : ": " + String.join(", ", m.matchedTerms()))
                    + (m.linkedToSpecies() ? ". Afecta a la especie identificada." : ".");
            out.add(new AnalysisResult.Cause(m.problem().name(), m.problem().type().name(), m.problem().type().label(),
                    m.problem().causalAgent(), m.score() >= 8 ? "MEDIA" : "BAJA", "HIPOTESIS", evidence,
                    m.problem().id()));
        }
        return out;
    }

    private static String mainRecommendationFallback(HealthStatus hs, List<ProblemMatch> matches, List<String> requested) {
        if (hs == HealthStatus.INDETERMINADO) {
            return "Toma fotografías adicionales para completar la evaluación"
                    + (requested.isEmpty() ? "." : ": " + String.join("; ", requested) + ".");
        }
        if (hs == HealthStatus.BUENA && matches.isEmpty()) {
            return "La planta no muestra síntomas visibles: mantén sus cuidados habituales y obsérvala periódicamente.";
        }
        if (!matches.isEmpty()) {
            ProblemMatch top = matches.get(0);
            String t = firstSentence(top.problem().treatment());
            return "Comprueba la hipótesis principal (" + top.problem().name() + ") antes de tratar"
                    + (t == null ? "." : ". Si se confirma: " + t);
        }
        return "Vigila la evolución de los síntomas y revisa riego, luz y drenaje.";
    }

    private static List<SourceRef> localSources(AnalysisResult.Identification id, LocalKnowledge local) {
        Map<String, SourceRef> refs = new LinkedHashMap<>();
        String name = id.candidates().get(0).scientificName();
        local.speciesFor(name).ifPresent(s -> s.sources().forEach(src -> refs.putIfAbsent(src.code() + name,
                new SourceRef(src.name(), src.searchLink(name), "BASE_LOCAL",
                        "Referencia registrada en la ficha de " + s.scientificName()))));
        for (ProblemMatch m : local.problems().stream().limit(4).toList()) {
            String term = searchTerm(m.problem().causalAgent(), m.problem().name());
            for (SourceInfo src : m.problem().sources()) {
                refs.putIfAbsent(src.code() + term, new SourceRef(src.name(), src.searchLink(term), "BASE_LOCAL",
                        "Referencia registrada para: " + m.problem().name()));
            }
        }
        Map<String, SourceRef> byUrl = new LinkedHashMap<>();
        for (SourceRef r : refs.values()) byUrl.putIfAbsent(r.url(), r);
        List<SourceRef> out = new ArrayList<>(byUrl.values());
        return out.size() > 8 ? out.subList(0, 8) : out;
    }

    /** Término de búsqueda limpio a partir del agente causal: "Fusarium oxysporum (f. sp...)" -> "Fusarium oxysporum". */
    static String searchTerm(String agent, String fallback) {
        if (agent == null || agent.isBlank()) return fallback;
        String t = agent.replaceAll("\\(.*?\\)", "").split("[,;]")[0].trim();
        return t.isBlank() ? fallback : t;
    }

    /** Prefiere fuentes con plantilla de búsqueda para que el enlace lleve al registro concreto. */
    static String bestLink(List<SourceInfo> sources, String term) {
        for (SourceInfo s : sources) {
            if (s.searchUrlTemplate() != null && !s.searchUrlTemplate().isBlank()) return s.searchLink(term);
        }
        return sources.isEmpty() ? null : sources.get(0).url();
    }

    // ---------------------------------------------------------------- evidencias

    record EvidencePack(List<ReasoningRequest.KnowledgeRecord> knowledge, List<ReasoningRequest.EvidenceItem> items,
                        Map<String, SourceRef> refsById, Map<String, String> evidenceIdByKnowledgeId) { }

    static EvidencePack evidence(LocalKnowledge local, String topScientificName, List<Evidence> external) {
        List<ReasoningRequest.KnowledgeRecord> knowledge = new ArrayList<>();
        List<ReasoningRequest.EvidenceItem> items = new ArrayList<>();
        Map<String, SourceRef> refs = new LinkedHashMap<>();
        Map<String, String> byKnowledge = new LinkedHashMap<>();
        int n = 1;
        Optional<SpeciesInfo> sp = local.speciesFor(topScientificName);
        if (sp.isPresent()) {
            SpeciesInfo s = sp.get();
            String sid = "S" + n++;
            String url = bestLink(s.sources(), s.scientificName());
            items.add(new ReasoningRequest.EvidenceItem(sid, "Base local VERDANT", "Ficha: " + s.scientificName(), url,
                    trim(nz(s.description(), "") + " " + nz(s.growingConditions(), ""), 700)));
            refs.put(sid, new SourceRef("Base local VERDANT — ficha de " + s.scientificName()
                    + refsSuffix(s.sources()), url, "BASE_LOCAL", null));
        }
        for (ProblemMatch m : local.problems()) {
            var p = m.problem();
            knowledge.add(new ReasoningRequest.KnowledgeRecord(p.id(), p.kind(), p.name(), p.type().name(),
                    p.causalAgent(), trim(p.symptoms(), 600), trim(p.treatment(), 500), trim(p.prevention(), 400),
                    m.matchedTerms(), round(m.score())));
            String sid = "S" + n++;
            byKnowledge.put(p.id(), sid);
            String url = bestLink(p.sources(), searchTerm(p.causalAgent(), p.name()));
            items.add(new ReasoningRequest.EvidenceItem(sid, "Base local VERDANT", p.name(), url,
                    trim("Síntomas: " + p.symptoms() + " Condiciones favorables: " + nz(p.favorableConditions(), "—"), 700)));
            refs.put(sid, new SourceRef("Base local VERDANT — " + p.name() + refsSuffix(p.sources()), url,
                    "BASE_LOCAL", null));
        }
        for (Evidence e : external) {
            String sid = "S" + n++;
            items.add(new ReasoningRequest.EvidenceItem(sid, e.sourceName(), e.title(), e.url(), trim(e.snippet(), 600)));
            refs.put(sid, new SourceRef(e.sourceName() + " — " + e.title().replaceFirst("^[A-Z]+: ", ""), e.url(), "API",
                    "Consultada en tiempo real durante este análisis"));
        }
        return new EvidencePack(knowledge, items, refs, byKnowledge);
    }

    private static String refsSuffix(List<SourceInfo> sources) {
        if (sources.isEmpty()) return "";
        return " (referencias: " + String.join(", ", sources.stream().map(SourceInfo::code).toList()) + ")";
    }

    // ---------------------------------------------------------------- informe rápido

    static QuickReport quick(AnalysisResult r, ReasoningResult reasoning, EvidencePack pack, List<String> notices) {
        AnalysisResult.Candidate best = r.identification().candidates().get(0);
        String ident = (r.identification().ambiguous() ? "Posiblemente " : "") + best.commonName()
                + " (" + best.scientificName() + ") — confianza " + Math.round(best.confidence() * 100) + "%";
        List<String> symptoms = r.symptoms().stream().map(AnalysisResult.Symptom::description).toList();
        if (reasoning == null) {
            return new QuickReport(r.analysisId(), Instant.now(), r.demo(), ident, best.scientificName(), r.health(),
                    r.health().rationale(), symptoms, r.causes(), r.mainRecommendation(), r.sources(), notices,
                    "Base local VERDANT (sin DeepSeek)");
        }
        AnalysisResult.Health health = mergeHealth(r.health(), reasoning);
        List<SourceRef> sources = citedSources(reasoning, pack);
        if (sources.isEmpty()) sources = r.sources();
        return new QuickReport(r.analysisId(), Instant.now(), r.demo(), ident, best.scientificName(), health,
                nz(reasoning.executiveSummary(), reasoning.generalAssessment()), symptoms, causes(reasoning, pack),
                nz(reasoning.mainRecommendation(), r.mainRecommendation()), sources, notices, reasoning.provider());
    }

    // ---------------------------------------------------------------- informe completo

    static CompleteReport complete(AnalysisResult r, ReasoningResult reasoning, EvidencePack pack,
                                   List<SourceStatus> statuses, LocalKnowledge local, List<String> notices) {
        AnalysisResult.Candidate best = r.identification().candidates().get(0);
        Optional<SpeciesInfo> sp = local.speciesFor(best.scientificName());
        String characteristics = sp.map(s -> trim(nz(s.description(), "") + " " + nz(s.leaves(), ""), 600))
                .orElse(r.identification().details() == null ? null
                        : join(r.identification().details().observedLeaves(),
                        r.identification().details().observedFlowersFruits()));
        List<SourceRef> bibliography = new ArrayList<>(pack.refsById().values());
        if (reasoning == null) {
            List<CompleteReport.Differential> diff = new ArrayList<>();
            for (ProblemMatch m : local.problems().stream().limit(5).toList()) {
                diff.add(new CompleteReport.Differential(m.problem().name(), m.problem().type().name(),
                        m.problem().type().label(), m.problem().causalAgent(), m.score() >= 8 ? "MEDIA" : "BAJA",
                        "HIPOTESIS",
                        m.matchedTerms().isEmpty() ? "Coincidencia parcial con la descripción de síntomas."
                                : "Síntomas coincidentes: " + String.join(", ", m.matchedTerms()) + ".",
                        "Sin razonamiento comparativo (DeepSeek no configurado): requiere confirmación.",
                        citationsFor(m.problem().id(), pack)));
            }
            List<String> treatments = new ArrayList<>();
            List<String> prevention = new ArrayList<>();
            if (!local.problems().isEmpty()) {
                ProblemMatch m = local.problems().get(0);
                addSentences(treatments, m.problem().treatment(), 3);
                addSentences(prevention, m.problem().prevention(), 3);
            }
            String summary = "Identificación: " + best.commonName() + " (" + best.scientificName() + "). Estado: "
                    + r.health().label().toLowerCase() + ". "
                    + (diff.isEmpty() ? "No se encontraron coincidencias en la base local para los síntomas observados."
                    : "La hipótesis con mayor coincidencia en la base local es " + diff.get(0).name() + ".");
            return new CompleteReport(r.analysisId(), Instant.now(), r.demo(), r.identification(), characteristics,
                    r.health(), r.symptoms(), summary, diff, null, r.mainRecommendation(), treatments, prevention,
                    r.additionalInfoNeeded(), bibliography, statuses, notices, "Base local VERDANT (sin DeepSeek)");
        }
        List<CompleteReport.Differential> diff = new ArrayList<>();
        if (reasoning.causes() != null) {
            for (ReasoningResult.Cause c : reasoning.causes()) {
                if (c.name() == null || c.name().isBlank()) continue;
                ProblemType t = ProblemType.parse(c.type());
                diff.add(new CompleteReport.Differential(c.name(), t.name(), t.label(), agentFor(c, local),
                        likelihood(c.likelihood()), status(c.status()), c.evidenceFor(), c.evidenceAgainst(),
                        validCitations(c.sourceIds(), pack)));
                if (diff.size() == 5) break;
            }
        }
        return new CompleteReport(r.analysisId(), Instant.now(), r.demo(), r.identification(),
                nz(reasoning.speciesCharacteristics(), characteristics), mergeHealth(r.health(), reasoning),
                r.symptoms(), nz(reasoning.executiveSummary(), reasoning.generalAssessment()), diff,
                reasoning.differentialNotes(), nz(reasoning.mainRecommendation(), r.mainRecommendation()),
                limit(reasoning.treatments(), 5), limit(reasoning.prevention(), 5),
                limit(reasoning.additionalInfoNeeded(), 4), bibliography, statuses, notices, reasoning.provider());
    }

    // ---------------------------------------------------------------- utilidades

    private static List<AnalysisResult.Cause> causes(ReasoningResult reasoning, EvidencePack pack) {
        List<AnalysisResult.Cause> out = new ArrayList<>();
        if (reasoning.causes() == null) return out;
        for (ReasoningResult.Cause c : reasoning.causes()) {
            if (c.name() == null || c.name().isBlank()) continue;
            ProblemType t = ProblemType.parse(c.type());
            out.add(new AnalysisResult.Cause(c.name(), t.name(), t.label(), null, likelihood(c.likelihood()),
                    status(c.status()), c.evidenceFor(), c.knowledgeId()));
            if (out.size() == 3) break;
        }
        return out;
    }

    private static String agentFor(ReasoningResult.Cause c, LocalKnowledge local) {
        if (c.knowledgeId() == null) return null;
        return local.problems().stream().filter(m -> m.problem().id().equals(c.knowledgeId()))
                .map(m -> m.problem().causalAgent()).findFirst().orElse(null);
    }

    private static List<SourceRef> citedSources(ReasoningResult reasoning, EvidencePack pack) {
        Set<String> ids = new LinkedHashSet<>();
        if (reasoning.causes() != null) {
            reasoning.causes().forEach(c -> { if (c.sourceIds() != null) ids.addAll(c.sourceIds()); });
        }
        List<SourceRef> out = new ArrayList<>();
        for (String id : ids) if (pack.refsById().containsKey(id)) out.add(pack.refsById().get(id));
        return out;
    }

    /** Solo se aceptan citas a evidencias que existen: se descartan identificadores inventados. */
    private static List<String> validCitations(List<String> ids, EvidencePack pack) {
        List<String> out = new ArrayList<>();
        if (ids == null) return out;
        for (String id : ids) {
            SourceRef ref = pack.refsById().get(id);
            if (ref != null) out.add("[" + id + "] " + ref.name());
        }
        return out;
    }

    private static List<String> citationsFor(String knowledgeId, EvidencePack pack) {
        String sid = pack.evidenceIdByKnowledgeId().get(knowledgeId);
        SourceRef ref = sid == null ? null : pack.refsById().get(sid);
        return ref == null ? List.of() : List.of("[" + sid + "] " + ref.name());
    }

    private static AnalysisResult.Health mergeHealth(AnalysisResult.Health visual, ReasoningResult reasoning) {
        if (reasoning.healthStatus() == null) return visual;
        HealthStatus hs = HealthStatus.parse(reasoning.healthStatus());
        return health(hs, nz(reasoning.generalAssessment(), visual.rationale()),
                reasoning.confidence() == null ? visual.confidence() : round(reasoning.confidence()));
    }

    static AnalysisResult.Health health(HealthStatus hs, String rationale, Double confidence) {
        return new AnalysisResult.Health(hs.name(), hs.label(), rationale,
                confidence == null ? null : round(conf(confidence)));
    }

    private static String likelihood(String l) {
        if (l == null) return "BAJA";
        String v = l.trim().toUpperCase();
        return v.equals("ALTA") || v.equals("MEDIA") ? v : "BAJA";
    }

    /** Nunca se presenta una causa como confirmada: eso exige examen presencial o de laboratorio. */
    private static String status(String s) {
        return s != null && s.trim().equalsIgnoreCase("PROBABLE") ? "PROBABLE" : "HIPOTESIS";
    }

    private static void addSentences(List<String> target, String text, int max) {
        if (text == null) return;
        int added = 0;
        for (String s : text.split("(?<=\\.)\\s+")) {
            if (s.isBlank()) continue;
            target.add(s.trim());
            if (++added == max) break;
        }
    }

    static String firstSentence(String text) {
        if (text == null || text.isBlank()) return null;
        int i = text.indexOf(". ");
        return i > 0 ? text.substring(0, i + 1) : text.trim();
    }

    private static List<String> limit(List<String> l, int n) {
        if (l == null) return List.of();
        List<String> c = clean(l);
        return c.size() > n ? c.subList(0, n) : c;
    }

    private static List<String> clean(List<String> l) {
        List<String> out = new ArrayList<>();
        for (String s : l) if (s != null && !s.isBlank()) out.add(s.trim());
        return out;
    }

    private static String join(String a, String b) {
        return (nz(a, "") + " " + nz(b, "")).trim();
    }

    static double conf(Double d) {
        if (d == null || d.isNaN()) return 0;
        double v = d > 1 ? d / 100.0 : d;
        return Math.max(0, Math.min(1, v));
    }

    static double round(double d) {
        return Math.round(d * 100.0) / 100.0;
    }

    static String nz(String a, String b) {
        return a == null || a.isBlank() ? b : a;
    }

    private static String firstWord(String s) {
        return s == null ? "" : s.trim().split("\\s+")[0];
    }

    static String trim(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
