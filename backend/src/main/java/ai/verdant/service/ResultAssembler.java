package ai.verdant.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ai.verdant.analysis.ImageFeatures;
import ai.verdant.analysis.ObservationCatalog;
import ai.verdant.analysis.ObservationCatalog.SymptomItem;
import ai.verdant.analysis.SpeciesKeyMatcher;
import ai.verdant.analysis.SpeciesKeyMatcher.SpeciesScore;
import ai.verdant.domain.HealthStatus;
import ai.verdant.domain.ProblemType;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemInfo;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemMatch;
import ai.verdant.knowledge.KnowledgeSnapshots.SourceInfo;
import ai.verdant.knowledge.KnowledgeSnapshots.SpeciesInfo;
import ai.verdant.search.Evidence;
import ai.verdant.search.SourceStatus;
import ai.verdant.service.LocalAnalysisEngine.Evaluation;
import ai.verdant.service.model.AnalysisResult;
import ai.verdant.service.model.CompleteReport;
import ai.verdant.service.model.QuickReport;
import ai.verdant.service.model.SourceRef;

/**
 * Construye las respuestas a partir de la evaluación local: identificación por clave
 * de rasgos, síntomas indicados, indicios de imagen y fichas de la base botánica.
 * Nada de lo que aparece aquí se inventa: cada causa procede de una ficha registrada
 * y cada recomendación de los campos de tratamiento, prevención o cultivo de esas fichas.
 */
final class ResultAssembler {

    static final String REPORTADO = "REPORTADO";
    static final String INDICIO = "INDICIO_IMAGEN";
    static final String SOSPECHADA = "SOSPECHADA";
    static final String HIPOTESIS = "HIPOTESIS";
    static final Set<String> INFECTIOUS = Set.of("HONGO", "BACTERIA", "VIRUS", "PLAGA");

    static final Map<String, String> METHOD = methodDescription();

    private ResultAssembler() { }

    private static Map<String, String> methodDescription() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("imagen", "Análisis local de color, luz y nitidez de cada foto (sin inteligencia artificial)");
        m.put("identificacion", "Clave de rasgos morfológicos comparada con las fichas de la base botánica");
        m.put("diagnostico", "Síntomas indicados comparados con las fichas de enfermedades y plagas de la base local");
        return m;
    }

    // ---------------------------------------------------------------- análisis inicial

    static AnalysisResult initial(String id, Instant createdAt, Evaluation ev, ObservationCatalog catalog) {
        List<ImageFeatures> images = ev.images();
        List<String> notices = new ArrayList<>();
        List<String> requested = requestedPhotos(ev);
        boolean anyUsable = images.stream().anyMatch(ImageFeatures::usable);
        if (!anyUsable) {
            List<String> issues = new ArrayList<>();
            images.forEach(f -> f.qualityIssues().forEach(q -> issues.add("Foto " + f.slot() + ": " + q)));
            String msg = "Las fotografías no permiten un análisis fiable"
                    + (issues.isEmpty() ? "." : ": " + String.join(" ", issues))
                    + " Para no darte un resultado inventado, te pedimos fotografías nuevas.";
            if (requested.isEmpty()) requested.add("Una fotografía nítida de la planta completa con buena luz natural");
            return new AnalysisResult(id, createdAt, AnalysisResult.NEEDS_MORE_PHOTOS, msg, null,
                    health(HealthStatus.INDETERMINADO, "Información visual insuficiente."), List.of(), List.of(),
                    "Toma las fotografías solicitadas y repite el análisis.", List.of(), List.of(), requested,
                    List.of(), notices, images, List.of(), METHOD);
        }

        AnalysisResult.Identification identification = identification(ev, catalog);
        List<AnalysisResult.Symptom> symptoms = symptoms(ev, catalog);
        List<AnalysisResult.Cause> causes = causes(ev, catalog);
        AnalysisResult.Health health = health(ev, catalog, causes);
        List<String> suggested = suggestedChecks(ev, catalog);
        String main = mainRecommendation(ev, causes, HealthStatus.valueOf(health.status()));
        List<String> recommendations = recommendations(ev, causes, HealthStatus.valueOf(health.status()));
        List<String> info = additionalInfo(ev, causes, catalog);
        notices.addAll(knowledgeNotices(ev));
        if (images.stream().anyMatch(f -> !f.indicators().isEmpty())) {
            notices.add("Los indicios de imagen se calculan por color y pueden deberse a la luz, al fondo o a la "
                    + "variedad de la planta. No son un diagnóstico: confírmalos en la observación guiada.");
        }
        String message = switch (identification.status()) {
            case "CONFIRMADA" -> "Análisis completado. La especie está confirmada por la información que aportaste.";
            case "PROBABLE" -> "Análisis completado. La identificación es probable; revisa los detalles.";
            case "INCIERTA" -> "Análisis completado. Hay varias especies compatibles: añade rasgos para afinar.";
            default -> "Análisis completado con información insuficiente para identificar la especie.";
        };
        return new AnalysisResult(id, createdAt, AnalysisResult.COMPLETED, message, identification, health, symptoms,
                causes, main, recommendations, info, requested, localSources(ev), notices, images, suggested, METHOD);
    }

    static AnalysisResult.Identification identification(Evaluation ev, ObservationCatalog catalog) {
        SpeciesKeyMatcher.KeyResult key = ev.key();
        List<AnalysisResult.Candidate> candidates = new ArrayList<>();
        for (SpeciesScore sc : key.candidates()) {
            SpeciesInfo s = sc.species();
            candidates.add(new AnalysisResult.Candidate(s.commonName(), s.scientificName(), s.family(), s.genus(),
                    round(sc.compatibility()), sc.matched(), sc.conflicts(), true, s.id(), sc.declared()));
        }
        boolean ambiguous = key.status() == SpeciesKeyMatcher.Status.INCIERTA
                || key.status() == SpeciesKeyMatcher.Status.INSUFICIENTE;
        String headline;
        if (candidates.isEmpty()) {
            headline = "Especie no identificada";
        } else {
            AnalysisResult.Candidate best = candidates.get(0);
            headline = switch (key.status()) {
                case CONFIRMADA -> best.commonName() + " (" + best.scientificName() + ")";
                case PROBABLE -> "Probablemente " + best.commonName() + " (" + best.scientificName() + ")";
                default -> "Especies compatibles con lo observado";
            };
        }
        Map<String, String> traits = ev.observation().traits();
        String observedLeaves = joinTraits(catalog, traits, "leafType", "leafShape", "leafMargin", "leafTexture");
        String observedFlowers = joinTraits(catalog, traits, "flowerColor", "fruit");
        String observedHabit = joinTraits(catalog, traits, "habit", "aroma", "spines", "latex");
        SpeciesInfo s = ev.topSpecies();
        AnalysisResult.Details details = new AnalysisResult.Details(
                s == null ? null : s.description(), s == null ? null : s.morphology(), s == null ? null : s.leaves(),
                s == null ? null : s.flowersFruits(), s == null ? null : s.distribution(),
                s == null ? null : s.growingConditions(), observedLeaves, observedFlowers, observedHabit,
                s != null && s.taxonomyVerified());
        String distinguishing = candidates.isEmpty() ? null
                : candidates.get(0).keyFeatures().isEmpty() ? null
                : "Rasgos que coinciden con la ficha de " + candidates.get(0).commonName() + ": "
                + String.join("; ", candidates.get(0).keyFeatures()) + ".";
        return new AnalysisResult.Identification(key.status().name(), key.status().label(), key.explanation(),
                ambiguous, headline, candidates, distinguishing, details);
    }

    static List<AnalysisResult.Symptom> symptoms(Evaluation ev, ObservationCatalog catalog) {
        List<AnalysisResult.Symptom> out = new ArrayList<>();
        List<String> locationLabels = new ArrayList<>();
        for (String code : ev.observation().locations()) catalog.location(code).ifPresent(l -> locationLabels.add(l.label()));
        String location = locationLabels.isEmpty() ? null : String.join(", ", locationLabels);
        for (String code : ev.observation().symptoms()) {
            catalog.symptom(code).ifPresent(item -> {
                ProblemType t = ProblemType.parse(item.category());
                out.add(new AnalysisResult.Symptom(item.label(), location, t.name(),
                        t == ProblemType.DESCONOCIDO ? "Origen por determinar" : "Sugiere: " + t.label().toLowerCase(),
                        item.severity(), REPORTADO));
            });
        }
        for (ImageFeatures f : ev.images()) {
            for (ImageFeatures.Indicator ind : f.indicators()) {
                out.add(new AnalysisResult.Symptom(ind.label() + ". " + ind.detail(), "Foto " + f.slot(),
                        ProblemType.DESCONOCIDO.name(), "Indicio de imagen sin confirmar", null, INDICIO));
            }
        }
        return out;
    }

    /** Causas posibles: solo problemas registrados en la base local cuyos síntomas coinciden con los indicados. */
    static List<AnalysisResult.Cause> causes(Evaluation ev, ObservationCatalog catalog) {
        List<AnalysisResult.Cause> out = new ArrayList<>();
        int suspected = 0;
        for (ProblemMatch m : ev.local().problems().stream().limit(4).toList()) {
            ProblemInfo p = m.problem();
            List<String> fromUser = contributingSymptoms(m, ev, catalog);
            boolean generic = p.speciesIds().isEmpty();
            boolean strong = m.matchedTerms().size() >= 3 && (m.linkedToSpecies() || generic);
            String status = strong && suspected < 2 ? SOSPECHADA : HIPOTESIS;
            if (SOSPECHADA.equals(status)) suspected++;
            StringBuilder evidence = new StringBuilder();
            if (!fromUser.isEmpty()) evidence.append("Coincide con lo que indicaste: ").append(String.join("; ", fromUser)).append(". ");
            if (!m.matchedTerms().isEmpty()) {
                evidence.append("Términos de la ficha que coinciden: ").append(String.join(", ", m.matchedTerms())).append(". ");
            }
            if (m.linkedToSpecies()) evidence.append("La especie identificada figura como hospedante en la ficha.");
            else if (generic) evidence.append("Problema general que puede afectar a cualquier especie.");
            else if (!ev.kbCandidates().isEmpty()) evidence.append("La especie identificada no figura entre sus hospedantes registrados.");
            out.add(new AnalysisResult.Cause(p.name(), p.type().name(), p.type().label(), p.causalAgent(),
                    likelihood(m, status), status, evidence.toString().trim(), p.id(), toConfirm(m)));
        }
        return out;
    }

    private static String likelihood(ProblemMatch m, String status) {
        if (SOSPECHADA.equals(status)) return m.score() >= 10 ? "ALTA" : "MEDIA";
        return m.score() >= 8 ? "MEDIA" : "BAJA";
    }

    private static List<String> contributingSymptoms(ProblemMatch m, Evaluation ev, ObservationCatalog catalog) {
        Set<String> matched = new LinkedHashSet<>(m.matchedTerms().stream().map(String::trim).toList());
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : ev.termsBySymptom().entrySet()) {
            if (e.getValue().stream().anyMatch(matched::contains)) {
                catalog.symptom(e.getKey()).map(SymptomItem::label).ifPresent(l -> out.add(l.toLowerCase()));
            }
        }
        return out;
    }

    /** Palabras clave de la ficha que el usuario no indicó: lo que conviene comprobar. */
    static String toConfirm(ProblemMatch m) {
        if (m.problem().keywords() == null) return null;
        Set<String> matched = new LinkedHashSet<>(m.matchedTerms().stream().map(String::trim).toList());
        List<String> missing = new ArrayList<>();
        for (String k : m.problem().keywords().split(",")) {
            String t = k.trim();
            if (!t.isEmpty() && !matched.contains(t)) missing.add(t);
            if (missing.size() == 4) break;
        }
        return missing.isEmpty() ? null : "Comprueba si también aparece: " + String.join(", ", missing) + ".";
    }

    static AnalysisResult.Health health(Evaluation ev, ObservationCatalog catalog, List<AnalysisResult.Cause> causes) {
        List<SymptomItem> items = ev.observation().symptoms().stream().map(catalog::symptom)
                .flatMap(java.util.Optional::stream).toList();
        List<String> indicators = new ArrayList<>();
        ev.images().forEach(f -> f.indicators().forEach(i -> indicators.add(i.label().toLowerCase())));
        String indicatorText = indicators.isEmpty() ? "" : " El análisis de color detectó: "
                + String.join("; ", new LinkedHashSet<>(indicators)) + ".";
        if (!items.isEmpty()) {
            long grave = items.stream().filter(i -> "grave".equals(i.severity())).count();
            long moderate = items.stream().filter(i -> "moderada".equals(i.severity())).count();
            boolean widespread = "toda".equals(ev.observation().extent());
            AnalysisResult.Cause suspected = causes.stream().filter(c -> SOSPECHADA.equals(c.status()))
                    .filter(c -> INFECTIOUS.contains(c.type())).findFirst().orElse(null);
            boolean attention = grave > 0 || moderate >= 2 || (widespread && moderate > 0) || suspected != null;
            String extent = ev.observation().extent() == null ? "" : switch (ev.observation().extent()) {
                case "pocas" -> " Afecta a unas pocas hojas.";
                case "varias" -> " Afecta a varias partes de la planta.";
                default -> " Afecta a casi toda la planta.";
            };
            String rationale = "Indicaste " + items.size() + (items.size() == 1 ? " síntoma" : " síntomas")
                    + (grave > 0 ? ", " + grave + " de ellos considerados graves en la base local" : "") + "." + extent
                    + (suspected == null ? "" : " Coinciden con un problema transmisible registrado en la base local: "
                    + suspected.name() + ". Conviene actuar pronto.")
                    + indicatorText;
            return health(attention ? HealthStatus.ATENCION : HealthStatus.ESTRES, rationale.trim());
        }
        if (ev.observation().noSymptomsReported()) {
            if (indicators.isEmpty()) {
                return health(HealthStatus.BUENA, "Indicaste que no ves síntomas y el análisis de color de las fotos "
                        + "no muestra indicios relevantes.");
            }
            return health(HealthStatus.INDETERMINADO, "Indicaste que no ves síntomas, pero el análisis de color "
                    + "muestra indicios que conviene revisar." + indicatorText);
        }
        return health(HealthStatus.INDETERMINADO, "No indicaste síntomas ni confirmaste que la planta esté sana, "
                + "así que no es posible evaluar su salud con seguridad." + indicatorText);
    }

    static List<String> suggestedChecks(Evaluation ev, ObservationCatalog catalog) {
        Set<String> reported = new LinkedHashSet<>(ev.observation().symptoms());
        Set<String> out = new LinkedHashSet<>();
        for (ImageFeatures f : ev.images()) {
            for (ImageFeatures.Indicator i : f.indicators()) {
                for (String code : i.relatedSymptoms()) {
                    if (!reported.contains(code)) catalog.symptom(code).ifPresent(item -> out.add(item.label()));
                }
            }
        }
        return new ArrayList<>(out).subList(0, Math.min(6, out.size()));
    }

    private static String mainRecommendation(Evaluation ev, List<AnalysisResult.Cause> causes, HealthStatus hs) {
        if (!causes.isEmpty()) {
            AnalysisResult.Cause top = causes.get(0);
            ProblemInfo p = problem(ev, top.knowledgeId());
            String t = p == null ? null : firstSentence(p.treatment());
            if (SOSPECHADA.equals(top.status())) {
                return "Se sospecha " + lower(top.name()) + ". " + (top.toConfirm() == null ? "" : top.toConfirm() + " ")
                        + (t == null ? "" : "Si se confirma: " + t);
            }
            return "Antes de tratar, comprueba la hipótesis principal (" + top.name() + ")"
                    + (top.toConfirm() == null ? "." : ": " + lower(top.toConfirm()));
        }
        if (!ev.observation().symptoms().isEmpty()) {
            return "Los síntomas indicados no coinciden con ningún problema registrado en la base local. Revisa riego, "
                    + "luz y drenaje y, si los síntomas avanzan, consulta a un especialista en sanidad vegetal.";
        }
        if (hs == HealthStatus.BUENA) {
            SpeciesInfo s = ev.identified() ? ev.topSpecies() : null;
            String care = s == null ? null : firstSentence(s.growingConditions());
            return "La planta no muestra síntomas: mantén sus cuidados habituales y revísala cada semana."
                    + (care == null ? "" : " Condiciones recomendadas: " + care);
        }
        return "Completa la observación guiada (síntomas o «No veo síntomas») para evaluar el estado de la planta.";
    }

    private static List<String> recommendations(Evaluation ev, List<AnalysisResult.Cause> causes, HealthStatus hs) {
        List<String> out = new ArrayList<>();
        if (!causes.isEmpty()) {
            ProblemInfo p = problem(ev, causes.get(0).knowledgeId());
            if (p != null) {
                String prev = firstSentence(p.prevention());
                if (prev != null) out.add("Prevención (" + p.name() + "): " + prev);
                if (p.type() == ProblemType.HONGO || p.type() == ProblemType.BACTERIA || p.type() == ProblemType.VIRUS
                        || p.type() == ProblemType.PLAGA) {
                    out.add("Aísla la planta de otras cercanas hasta aclarar la causa y retira las partes muy dañadas.");
                }
            }
        }
        List<String> ctx = ev.observation().context();
        if (ctx.contains("riego_frecuente")) out.add("Deja secar la capa superior del sustrato entre riegos y comprueba que la maceta drena.");
        if (ctx.contains("sustrato_seco")) out.add("Riega en profundidad cuando el sustrato esté seco y evita ciclos de sequía extrema.");
        if (ctx.contains("sol_intenso")) out.add("Aclimata la planta al sol de forma gradual y protégela en las horas de más calor.");
        if (ctx.contains("frio")) out.add("Protege la planta del frío y espera a que rebrote antes de podar lo dañado.");
        SpeciesInfo s = ev.identified() ? ev.topSpecies() : null;
        if (s != null && s.growingConditions() != null && out.size() < 4) {
            out.add("Cuidados de " + lower(s.commonName()) + ": " + firstSentence(s.growingConditions()));
        }
        if (hs == HealthStatus.BUENA && out.isEmpty()) {
            out.add("Revisa la planta cada semana, incluido el envés de las hojas.");
        }
        return out;
    }

    private static List<String> additionalInfo(Evaluation ev, List<AnalysisResult.Cause> causes, ObservationCatalog catalog) {
        List<String> out = new ArrayList<>();
        switch (ev.key().status()) {
            case INSUFICIENTE -> out.add("Indica la especie si la conoces o describe la planta (porte, tipo y borde de la hoja, flores, frutos).");
            case INCIERTA -> out.add("Añade rasgos que distingan las especies compatibles: forma y borde de la hoja, flores o frutos.");
            case PROBABLE -> out.add("Para confirmar la especie, compárala con la ficha botánica o con un ejemplar identificado.");
            default -> { }
        }
        if (!causes.isEmpty() && ev.observation().locations().isEmpty()) {
            out.add("Indica dónde aparecen los síntomas (hojas viejas, hojas jóvenes, envés, frutos) para distinguir causas.");
        }
        if (!causes.isEmpty() && ev.observation().context().isEmpty()) {
            out.add("Indica el riego y la exposición recientes: ayudan a separar problemas de cultivo de enfermedades.");
        }
        return out;
    }

    private static List<String> requestedPhotos(Evaluation ev) {
        List<String> out = new ArrayList<>();
        for (ImageFeatures f : ev.images()) {
            if (f.qualityIssues().isEmpty()) continue;
            out.add("Repite la foto " + f.slot() + " (" + f.role().toLowerCase() + "): "
                    + String.join(" ", f.qualityIssues()).toLowerCase());
        }
        boolean hasSymptomPhoto = ev.images().stream().anyMatch(f -> f.slot() == 3);
        if (!ev.observation().symptoms().isEmpty() && !hasSymptomPhoto) {
            out.add("Un primer plano de la zona con síntomas (hueco 3) ayudaría a revisarlos.");
        }
        return out;
    }

    /** Avisos de registros incompletos de la base local usados en este análisis (no se ocultan). */
    static List<String> knowledgeNotices(Evaluation ev) {
        List<String> out = new ArrayList<>();
        SpeciesInfo s = ev.topSpecies();
        if (s != null) {
            if (!s.taxonomyVerified()) {
                out.add("La taxonomía de la ficha de " + s.scientificName() + " aún no se ha verificado con GBIF.");
            }
            if (s.sources().isEmpty()) out.add("La ficha de " + s.scientificName() + " no tiene fuentes registradas.");
        }
        for (ProblemMatch m : ev.local().problems().stream().limit(4).toList()) {
            ProblemInfo p = m.problem();
            List<String> missing = new ArrayList<>();
            if (blank(p.treatment())) missing.add("tratamiento");
            if ("ENFERMEDAD".equals(p.kind()) && blank(p.prevention())) missing.add("prevención");
            if (p.sources().isEmpty()) missing.add("fuentes");
            if (!missing.isEmpty()) {
                out.add("La ficha «" + p.name() + "» está incompleta (falta: " + String.join(", ", missing) + ").");
            }
        }
        return out;
    }

    private static List<SourceRef> localSources(Evaluation ev) {
        Map<String, SourceRef> refs = new LinkedHashMap<>();
        SpeciesInfo s = ev.topSpecies();
        if (s != null) {
            String name = s.scientificName();
            s.sources().forEach(src -> refs.putIfAbsent(src.code() + name, new SourceRef(src.name(),
                    src.searchLink(name), "BASE_LOCAL", "Referencia registrada en la ficha de " + name)));
        }
        for (ProblemMatch m : ev.local().problems().stream().limit(4).toList()) {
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

    // ---------------------------------------------------------------- informe rápido

    static QuickReport quick(AnalysisResult r, List<String> notices) {
        AnalysisResult.Identification id = r.identification();
        String ident = identificationLine(id);
        String scientific = id.candidates().isEmpty() ? null : id.candidates().get(0).scientificName();
        List<String> symptoms = r.symptoms().stream()
                .map(s -> INDICIO.equals(s.origin()) ? "Indicio de imagen: " + s.description() : s.description()).toList();
        StringBuilder summary = new StringBuilder();
        summary.append(id.statusLabel()).append(". ").append(r.health().label()).append(": ")
                .append(r.health().rationale());
        if (!r.causes().isEmpty()) {
            AnalysisResult.Cause c = r.causes().get(0);
            summary.append(SOSPECHADA.equals(c.status()) ? " Enfermedad o problema sospechado: " : " Hipótesis principal: ")
                    .append(c.name()).append('.');
        }
        return new QuickReport(r.analysisId(), Instant.now(), ident, scientific, r.health(), summary.toString(), symptoms,
                r.causes().size() > 3 ? r.causes().subList(0, 3) : r.causes(), r.mainRecommendation(), r.sources(),
                notices, id.status(), "Base de conocimiento local VERDANT (sin inteligencia artificial)");
    }

    static String identificationLine(AnalysisResult.Identification id) {
        if (id.candidates().isEmpty()) return "Especie no identificada (información insuficiente)";
        AnalysisResult.Candidate best = id.candidates().get(0);
        return switch (id.status()) {
            case "CONFIRMADA" -> best.commonName() + " (" + best.scientificName() + ") — confirmada";
            case "PROBABLE" -> "Probablemente " + best.commonName() + " (" + best.scientificName() + ")";
            default -> "Incierta. Compatibles: " + String.join(", ", id.candidates().stream()
                    .map(c -> c.commonName() + " (" + c.scientificName() + ")").toList());
        };
    }

    // ---------------------------------------------------------------- informe completo

    record EvidencePack(Map<String, SourceRef> refsById, Map<String, String> evidenceIdByKnowledgeId) { }

    static EvidencePack evidence(Evaluation ev, List<Evidence> external) {
        Map<String, SourceRef> refs = new LinkedHashMap<>();
        Map<String, String> byKnowledge = new LinkedHashMap<>();
        int n = 1;
        SpeciesInfo s = ev.topSpecies();
        if (s != null) {
            refs.put("S" + n++, new SourceRef("Base local VERDANT — ficha de " + s.scientificName()
                    + refsSuffix(s.sources()), bestLink(s.sources(), s.scientificName()), "BASE_LOCAL", null));
        }
        for (ProblemMatch m : ev.local().problems()) {
            ProblemInfo p = m.problem();
            String sid = "S" + n++;
            byKnowledge.put(p.id(), sid);
            refs.put(sid, new SourceRef("Base local VERDANT — " + p.name() + refsSuffix(p.sources()),
                    bestLink(p.sources(), searchTerm(p.causalAgent(), p.name())), "BASE_LOCAL", null));
        }
        for (Evidence e : external) {
            refs.put("S" + n++, new SourceRef(e.sourceName() + " — " + e.title().replaceFirst("^[A-Z]+: ", ""), e.url(),
                    "API", "Consultada en tiempo real durante este análisis"));
        }
        return new EvidencePack(refs, byKnowledge);
    }

    static CompleteReport complete(AnalysisResult r, Evaluation ev, EvidencePack pack, List<SourceStatus> statuses,
                                   List<String> notices) {
        SpeciesInfo s = ev.topSpecies();
        String characteristics = s == null ? null
                : trim(nz(s.description(), "") + " " + nz(s.morphology(), "") + " " + nz(s.leaves(), ""), 700);
        List<CompleteReport.Differential> diff = new ArrayList<>();
        int i = 0;
        for (ProblemMatch m : ev.local().problems().stream().limit(5).toList()) {
            ProblemInfo p = m.problem();
            AnalysisResult.Cause c = i < r.causes().size() ? r.causes().get(i) : null;
            String status = c != null && c.knowledgeId().equals(p.id()) ? c.status() : HIPOTESIS;
            String evidenceFor = c != null && c.knowledgeId().equals(p.id()) ? c.evidence()
                    : "Síntomas coincidentes: " + String.join(", ", m.matchedTerms()) + ".";
            String against = nz(toConfirm(m), "");
            if (!m.linkedToSpecies() && !p.speciesIds().isEmpty() && !ev.kbCandidates().isEmpty()) {
                against = (against + " La especie identificada no figura entre sus hospedantes registrados.").trim();
            }
            diff.add(new CompleteReport.Differential(p.name(), p.type().name(), p.type().label(), p.causalAgent(),
                    likelihood(m, status), status, evidenceFor, against.isBlank() ? null : against,
                    citationsFor(p.id(), pack)));
            i++;
        }
        List<String> treatments = new ArrayList<>();
        List<String> prevention = new ArrayList<>();
        if (!ev.local().problems().isEmpty()) {
            ProblemInfo top = ev.local().problems().get(0).problem();
            boolean suspected = !r.causes().isEmpty() && SOSPECHADA.equals(r.causes().get(0).status());
            List<String> t = new ArrayList<>();
            addSentences(t, top.treatment(), 4);
            for (String x : t) treatments.add(suspected ? x : "Si se confirma " + lower(top.name()) + ": " + x);
            addSentences(prevention, top.prevention(), 3);
        }
        if (s != null && s.growingConditions() != null && prevention.size() < 5) {
            prevention.add("Condiciones de cultivo de " + lower(s.commonName()) + ": " + firstSentence(s.growingConditions()));
        }
        String summary = r.identification().statusLabel() + ": " + identificationLine(r.identification()) + ". "
                + "Estado: " + r.health().label().toLowerCase() + ". "
                + (diff.isEmpty() ? (ev.observation().symptoms().isEmpty()
                        ? "No se indicaron síntomas, por lo que no hay diagnóstico diferencial."
                        : "Los síntomas indicados no coinciden con ningún problema registrado en la base local.")
                : (SOSPECHADA.equals(diff.get(0).status()) ? "Problema sospechado: " : "Hipótesis con mayor coincidencia: ")
                + diff.get(0).name() + ".");
        String notes = diff.size() > 1
                ? "Las causas se ordenan por coincidencia de síntomas con las fichas de la base local. Ninguna se da por "
                + "confirmada: la confirmación requiere examen presencial o análisis de laboratorio."
                : null;
        List<SourceRef> bibliography = new ArrayList<>(pack.refsById().values());
        return new CompleteReport(r.analysisId(), Instant.now(), r.identification(), characteristics, r.health(),
                r.symptoms(), summary, diff, notes, r.mainRecommendation(), limit(treatments, 5), limit(prevention, 5),
                r.additionalInfoNeeded(), bibliography, statuses, notices,
                "Base de conocimiento local VERDANT y fuentes especializadas (sin inteligencia artificial)");
    }

    // ---------------------------------------------------------------- utilidades

    private static ProblemInfo problem(Evaluation ev, String id) {
        return ev.local().problems().stream().map(ProblemMatch::problem).filter(p -> p.id().equals(id)).findFirst()
                .orElse(null);
    }

    private static String joinTraits(ObservationCatalog catalog, Map<String, String> traits, String... codes) {
        List<String> parts = new ArrayList<>();
        for (String c : codes) {
            String v = traits.get(c);
            if (v != null) parts.add(catalog.traitLabel(c, v));
        }
        return parts.isEmpty() ? null : String.join("; ", parts);
    }

    private static List<String> citationsFor(String knowledgeId, EvidencePack pack) {
        String sid = pack.evidenceIdByKnowledgeId().get(knowledgeId);
        SourceRef ref = sid == null ? null : pack.refsById().get(sid);
        return ref == null ? List.of() : List.of("[" + sid + "] " + ref.name());
    }

    private static String refsSuffix(List<SourceInfo> sources) {
        if (sources.isEmpty()) return "";
        return " (referencias: " + String.join(", ", sources.stream().map(SourceInfo::code).toList()) + ")";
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

    static AnalysisResult.Health health(HealthStatus hs, String rationale) {
        return new AnalysisResult.Health(hs.name(), hs.label(), rationale, null);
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
        return l.size() > n ? l.subList(0, n) : l;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String lower(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    static double round(double d) {
        return Math.round(d * 100.0) / 100.0;
    }

    static String nz(String a, String b) {
        return a == null || a.isBlank() ? b : a;
    }

    static String trim(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
