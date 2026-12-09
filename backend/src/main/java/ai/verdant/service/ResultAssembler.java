package ai.verdant.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ai.verdant.analysis.ImageFeatures;
import ai.verdant.domain.HealthStatus;
import ai.verdant.domain.ProblemType;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemInfo;
import ai.verdant.knowledge.KnowledgeSnapshots.SourceInfo;
import ai.verdant.knowledge.KnowledgeSnapshots.SpeciesInfo;
import ai.verdant.search.Evidence;
import ai.verdant.search.SourceStatus;
import ai.verdant.service.AutoAnalysisEngine.AutoIdentification;
import ai.verdant.service.AutoAnalysisEngine.DetectedDisease;
import ai.verdant.service.AutoAnalysisEngine.Evaluation;
import ai.verdant.service.AutoAnalysisEngine.PhotoCheck;
import ai.verdant.service.AutoAnalysisEngine.ProblemMatch;
import ai.verdant.service.model.AnalysisResult;
import ai.verdant.service.model.CompleteReport;
import ai.verdant.service.model.QuickReport;
import ai.verdant.service.model.SourceRef;

/**
 * Construye las respuestas a partir de la evaluación automática (modelos de reconocimiento + análisis de color +
 * base de conocimiento). Mismas reglas que frontend/src/engine/analysis.ts. Cada causa procede del modelo de hojas
 * o de una ficha registrada, y cada recomendación de los campos de tratamiento, prevención o cultivo de las fichas.
 */
final class ResultAssembler {

    static final String INSUFFICIENT = AutoAnalysisEngine.INSUFFICIENT_MESSAGE;
    static final Set<String> INFECTIOUS = Set.of("HONGO", "BACTERIA", "VIRUS", "PLAGA");
    static final Map<String, String> METHOD = methodDescription();
    static final String REPORT_METHOD = "Análisis automático de las fotos (Pl@ntNet, MobileCLIP, modelo de hojas "
            + "PlantVillage y color) contrastado con la base de conocimiento VERDANT";
    private static final Map<String, String> STATUS_LABEL = Map.of(
            "CONFIRMADA", "Identificación confirmada",
            "PROBABLE", "Identificación probable",
            "INCIERTA", "Identificación incierta",
            "INSUFICIENTE", "Información insuficiente para identificar");

    private ResultAssembler() { }

    private static Map<String, String> methodDescription() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("especie", "Pl@ntNet (PlantCLEF 2024, 7 806 especies) y MobileCLIP, ejecutados en el servidor con ONNX Runtime");
        m.put("enfermedades", "Modelo de hojas PlantVillage (38 enfermedades o estados sanos de 14 cultivos), solo en fotos de hojas");
        m.put("color", "Medición de color, luz y nitidez de cada foto");
        m.put("conocimiento", "Base de conocimiento botánica VERDANT: fichas de especies, enfermedades, plagas, tratamientos y fuentes");
        return m;
    }

    // ---------------------------------------------------------------- análisis inicial (PLANTEAR)

    static AnalysisResult initial(String id, Instant createdAt, Evaluation ev) {
        List<ImageFeatures> images = ev.images();
        boolean anyUsable = images.stream().anyMatch(ImageFeatures::usable);
        if (!anyUsable || ev.checks().stream().noneMatch(PhotoCheck::isPlant)) {
            return new AnalysisResult(id, createdAt, AnalysisResult.NEEDS_MORE_PHOTOS, INSUFFICIENT, null,
                    health(HealthStatus.INDETERMINADO, ev.id().explanation()), List.of(), List.of(),
                    "Sube una fotografía nítida de la planta con buena luz natural y vuelve a pulsar PLANTEAR.",
                    List.of(), List.of(), photoSuggestions(ev), modelSources(ev), List.of(), images, List.of(), METHOD);
        }
        AutoIdentification aid = ev.id();
        List<AnalysisResult.Candidate> candidates = candidatesOf(aid);
        AnalysisResult.Candidate best = candidates.isEmpty() ? null : candidates.get(0);
        SpeciesInfo s = ev.kbSpecies();
        String headline = best == null ? "Especie no identificada" : "PROBABLE".equals(aid.status())
                ? "Probablemente " + (best.inKnowledgeBase() ? best.commonName() + " (" + best.scientificName() + ")" : best.scientificName())
                : "Varias especies posibles";
        AnalysisResult.Health h = healthOf(ev);
        List<AnalysisResult.Cause> cs = causes(ev);
        String organs = String.join("; ", ev.checks().stream().filter(PhotoCheck::isPlant)
                .map(c -> "foto " + c.slot() + ": " + AutoAnalysisEngine.ORGAN_ES.getOrDefault(c.organ(), c.organ())).toList());
        String message = switch (aid.status()) {
            case "PROBABLE" -> "Análisis automático completado.";
            case "INCIERTA" -> "Análisis automático completado. La especie no se pudo determinar con seguridad.";
            default -> INSUFFICIENT;
        };
        AnalysisResult.Identification identification = new AnalysisResult.Identification(aid.status(),
                STATUS_LABEL.get(aid.status()), aid.explanation(), !"PROBABLE".equals(aid.status()), headline, candidates,
                best == null ? null : "Lo que muestran las fotos: " + organs + ". " + String.join(". ", best.keyFeatures()) + ".",
                new AnalysisResult.Details(s == null ? null : s.description(), s == null ? null : s.morphology(),
                        s == null ? null : s.leaves(), s == null ? null : s.flowersFruits(), s == null ? null : s.distribution(),
                        s == null ? null : s.growingConditions(), null, null, organs.isEmpty() ? null : organs,
                        s != null && s.taxonomyVerified()));
        return new AnalysisResult(id, createdAt, AnalysisResult.COMPLETED, message, identification, h, symptomsOf(ev), cs,
                mainRecommendation(ev, cs, h), recommendations(ev, cs), List.of(), photoSuggestions(ev), localSources(ev),
                knowledgeNotices(ev), images, List.of(), METHOD);
    }

    private static List<AnalysisResult.Candidate> candidatesOf(AutoIdentification id) {
        return id.candidates().stream().map(c -> new AnalysisResult.Candidate(c.commonName(), c.scientificName(), c.family(),
                c.genus(), round(c.score()), c.evidence(), List.of(), c.kb() != null, c.kb() == null ? null : c.kb().id(),
                false, c.source())).toList();
    }

    private static String colorText(List<ImageFeatures> images) {
        Set<String> list = new LinkedHashSet<>();
        for (ImageFeatures f : images) for (ImageFeatures.Indicator i : f.indicators()) list.add(i.label().toLowerCase());
        return list.isEmpty() ? "" : " El análisis de color también detectó: " + String.join("; ", list) + ".";
    }

    static AnalysisResult.Health healthOf(Evaluation ev) {
        List<DetectedDisease> sick = ev.detected().stream().filter(d -> !d.label().healthy())
                .sorted((a, b) -> Double.compare(b.prob(), a.prob())).toList();
        String color = colorText(ev.images());
        if (!sick.isEmpty()) {
            DetectedDisease d = sick.get(0);
            return new AnalysisResult.Health("ATENCION", HealthStatus.ATENCION.label(), "El modelo de hojas reconoce un patrón de "
                    + lower(d.label().name()) + " en la foto " + d.slot() + " (" + pct(d.prob()) + "). "
                    + "Es un problema transmisible: conviene actuar pronto y confirmarlo." + color, d.prob());
        }
        if (ev.images().stream().anyMatch(f -> !f.indicators().isEmpty())) {
            return health(HealthStatus.ESTRES, "Las fotos muestran cambios de color que pueden indicar estrés o el comienzo de un problema."
                    + color + " No bastan para un diagnóstico.");
        }
        if (ev.healthyLeaf() != null) {
            return new AnalysisResult.Health("BUENA", HealthStatus.BUENA.label(), "El modelo de hojas considera sana la hoja de la foto "
                    + ev.healthyLeaf().slot() + " (" + pct(ev.healthyLeaf().prob()) + ") y no se detectaron manchas ni cambios de color.",
                    ev.healthyLeaf().prob());
        }
        boolean plant = ev.checks().stream().anyMatch(PhotoCheck::isPlant);
        String unsure = ev.rejected().isEmpty() ? "" : " Resultados descartados por poca seguridad: " + String.join("; ", ev.rejected()) + ".";
        if (plant && "PROBABLE".equals(ev.id().status()) && ev.rejected().isEmpty()) {
            boolean leaf = ev.checks().stream().anyMatch(c -> "HOJA".equals(c.organ()));
            return health(HealthStatus.BUENA, "No se detectaron manchas, amarilleo ni zonas secas en las fotos."
                    + (leaf ? "" : " Sin una foto cercana de las hojas la revisión es más limitada."));
        }
        if (plant) {
            String lead = "PROBABLE".equals(ev.id().status())
                    ? "La especie se identificó, pero el estado de las hojas no se pudo evaluar con seguridad, "
                    : "Los modelos no reconocen con seguridad la planta ni el estado de sus hojas, ";
            return health(HealthStatus.INDETERMINADO, lead + "así que no es posible afirmar si está sana o enferma."
                    + unsure + " " + INSUFFICIENT);
        }
        return health(HealthStatus.INDETERMINADO, "No se reconoce una planta en las fotos, así que no es posible evaluar su salud.");
    }

    private static ProblemType typeOf(DetectedDisease d) {
        if (d.problem() != null) return d.problem().type();
        String n = d.label().name().toLowerCase();
        if (n.contains("virus")) return ProblemType.VIRUS;
        if (n.contains("bacteria") || n.contains("hlb")) return ProblemType.BACTERIA;
        if (n.contains("araña")) return ProblemType.PLAGA;
        return ProblemType.HONGO;
    }

    static List<AnalysisResult.Symptom> symptomsOf(Evaluation ev) {
        List<AnalysisResult.Symptom> out = new ArrayList<>();
        for (DetectedDisease d : ev.detected()) {
            if (d.label().healthy()) continue;
            out.add(new AnalysisResult.Symptom("Patrón de " + lower(d.label().name()) + " en la hoja (confianza " + pct(d.prob()) + ")",
                    "Foto " + d.slot(), typeOf(d).name(), "Detectado por el modelo de hojas", null, "DETECTADO_MODELO"));
        }
        for (ImageFeatures f : ev.images()) {
            for (ImageFeatures.Indicator ind : f.indicators()) {
                out.add(new AnalysisResult.Symptom(ind.label() + ". " + ind.detail(), "Foto " + f.slot(), "DESCONOCIDO",
                        "Medido en el color de la foto", null, "INDICIO_IMAGEN"));
            }
        }
        return out;
    }

    private static String toConfirm(ProblemInfo p) {
        if (p.keywords() == null) return null;
        List<String> kws = new ArrayList<>();
        for (String k : p.keywords().split(",")) if (!k.isBlank() && kws.size() < 4) kws.add(k.trim());
        return kws.isEmpty() ? null : "Para confirmarlo, revisa si la planta muestra: " + String.join(", ", kws) + ".";
    }

    private static String slots(List<Integer> slots) {
        return String.join(", ", slots.stream().map(String::valueOf).toList());
    }

    static List<AnalysisResult.Cause> causes(Evaluation ev) {
        List<AnalysisResult.Cause> out = new ArrayList<>();
        for (ProblemMatch m : ev.problems()) {
            ProblemInfo p = m.problem();
            if ("MODELO".equals(m.origin())) {
                String host = ev.kbSpecies() == null ? "" : m.linked()
                        ? " " + ev.kbSpecies().commonName() + " figura como hospedante en la ficha."
                        : " La especie identificada no figura entre sus hospedantes registrados.";
                double prob = m.prob() == null ? 0 : m.prob();
                out.add(new AnalysisResult.Cause(p.name(), p.type().name(), p.type().label(), p.causalAgent(),
                        prob >= 0.9 ? "ALTA" : "MEDIA", "SOSPECHADA", "El modelo de hojas reconoce este patrón en la foto "
                        + slots(m.slots()) + " (" + pct(prob) + "). Síntomas descritos en la ficha: "
                        + nz(firstSentence(p.symptoms()), "—") + host, p.id(), toConfirm(p)));
            } else {
                out.add(new AnalysisResult.Cause(p.name(), p.type().name(), p.type().label(), p.causalAgent(),
                        m.score() >= 8 ? "MEDIA" : "BAJA", "HIPOTESIS", "El análisis de color de la foto " + slots(m.slots())
                        + " muestra signos que la ficha asocia a este problema: " + String.join(", ", m.matchedTerms()) + "."
                        + (m.linked() ? " La especie identificada figura como hospedante." : ""), p.id(), toConfirm(p)));
            }
        }
        for (DetectedDisease d : ev.extraCauses()) {
            ProblemType t = typeOf(d) == ProblemType.BACTERIA ? ProblemType.BACTERIA : ProblemType.HONGO;
            out.add(new AnalysisResult.Cause(d.label().name(), t.name(), t.label(), null, d.prob() >= 0.9 ? "ALTA" : "MEDIA",
                    "SOSPECHADA", "El modelo de hojas reconoce este patrón en la foto " + d.slot() + " (" + pct(d.prob())
                    + "). La base local aún no tiene una ficha de este problema.", null,
                    "Consulta a un técnico agrícola o un laboratorio de sanidad vegetal para confirmarlo."));
        }
        List<AnalysisResult.Cause> sorted = new ArrayList<>(out);
        sorted.sort((a, b) -> a.status().equals(b.status()) ? 0 : "SOSPECHADA".equals(a.status()) ? -1 : 1);
        return sorted.size() > 4 ? List.copyOf(sorted.subList(0, 4)) : sorted;
    }

    private static ProblemInfo problemById(Evaluation ev, String id) {
        if (id == null) return null;
        return ev.problems().stream().map(ProblemMatch::problem).filter(p -> p.id().equals(id)).findFirst().orElse(null);
    }

    static String mainRecommendation(Evaluation ev, List<AnalysisResult.Cause> cs, AnalysisResult.Health h) {
        if (!cs.isEmpty()) {
            AnalysisResult.Cause top = cs.get(0);
            ProblemInfo p = problemById(ev, top.knowledgeId());
            String t = p == null ? null : firstSentence(p.treatment());
            if ("SOSPECHADA".equals(top.status())) {
                return "Se sospecha " + lower(top.name()) + ". " + nz(t, "Retira las hojas afectadas y consulta a un especialista.");
            }
            return ("Vigila la evolución de la planta: los signos de color podrían deberse a " + lower(top.name()) + ". "
                    + nz(top.toConfirm(), "")).trim();
        }
        if ("INSUFICIENTE".equals(ev.id().status()) || "INDETERMINADO".equals(h.status())) return INSUFFICIENT;
        if ("ESTRES".equals(h.status())) {
            return "Revisa el riego, la luz y el drenaje: los cambios de color suelen empezar por ahí. Vuelve a fotografiar la planta en unos días.";
        }
        String care = ev.kbSpecies() == null ? null : firstSentence(ev.kbSpecies().growingConditions());
        return "La planta no muestra problemas visibles: mantén sus cuidados habituales y revísala cada semana."
                + (care == null ? "" : " Cuidados recomendados: " + care);
    }

    static List<String> recommendations(Evaluation ev, List<AnalysisResult.Cause> cs) {
        List<String> out = new ArrayList<>();
        ProblemInfo p = cs.isEmpty() ? null : problemById(ev, cs.get(0).knowledgeId());
        if (p != null) {
            for (String s : sentences(p.treatment(), 2)) out.add("Manejo (" + p.name() + "): " + s);
            String prev = firstSentence(p.prevention());
            if (prev != null) out.add("Prevención: " + prev);
            if (INFECTIOUS.contains(p.type().name())) out.add("Aísla la planta de otras cercanas y retira las partes muy dañadas.");
        } else if (!cs.isEmpty()) {
            out.add("Retira las hojas afectadas, evita mojar el follaje al regar y mejora la ventilación.");
        }
        SpeciesInfo s = ev.kbSpecies();
        if (s != null && s.growingConditions() != null && out.size() < 5) {
            out.add("Cuidados de " + lower(s.commonName()) + ": " + firstSentence(s.growingConditions()));
        }
        if (s == null && "PROBABLE".equals(ev.id().status())) {
            out.add("Consulta la ficha de " + ev.id().candidates().get(0).scientificName() + " en GBIF o POWO para conocer sus cuidados.");
        }
        if (out.isEmpty()) out.add("Revisa la planta cada semana, incluido el envés de las hojas.");
        return out.size() > 5 ? List.copyOf(out.subList(0, 5)) : out;
    }

    /** Sugerencias opcionales para mejorar el análisis: siempre sobre las fotos, nunca preguntas sobre síntomas. */
    static List<String> photoSuggestions(Evaluation ev) {
        List<String> out = new ArrayList<>();
        for (ImageFeatures f : ev.images()) {
            if (!f.qualityIssues().isEmpty()) out.add("Foto " + f.slot() + ": " + String.join(" ", f.qualityIssues()).toLowerCase());
        }
        for (PhotoCheck c : ev.checks()) {
            if (!c.isPlant()) out.add("En la foto " + c.slot() + " no se reconoce una planta (parece: "
                    + AutoAnalysisEngine.ORGAN_ES.getOrDefault(c.organ(), c.organ()) + ").");
        }
        if ("INCIERTA".equals(ev.id().status()) || "INSUFICIENTE".equals(ev.id().status())) {
            out.add("Opcional: una foto más nítida de la flor o de las hojas, o desde otro ángulo, puede mejorar la identificación.");
        }
        if (ev.checks().stream().noneMatch(c -> "HOJA".equals(c.organ()))) {
            out.add("Opcional: una foto cercana de una hoja permite revisar enfermedades con el modelo de hojas.");
        }
        return out;
    }

    static List<String> knowledgeNotices(Evaluation ev) {
        List<String> out = new ArrayList<>();
        if (ev.kbSpecies() != null && !ev.kbSpecies().taxonomyVerified()) {
            out.add("La taxonomía de la ficha de " + ev.kbSpecies().scientificName() + " aún no se ha verificado con GBIF.");
        }
        if (!ev.vision().diseaseModelAvailable()) {
            out.add("El modelo de enfermedades de hoja no está instalado; la salud se evaluó solo con el análisis de color.");
        }
        if (!ev.rejected().isEmpty()) {
            out.add("Resultados del modelo de hojas descartados por baja confianza o incoherencia: " + String.join("; ", ev.rejected()) + ".");
        }
        out.add("Los modelos de reconocimiento pueden equivocarse. Los resultados son orientativos y no sustituyen la revisión de un especialista.");
        return out;
    }

    static List<SourceRef> modelSources(Evaluation ev) {
        List<SourceRef> refs = new ArrayList<>();
        refs.add(new SourceRef("Pl@ntNet — modelo MobileNetV4 entrenado con PlantCLEF 2024 (Apache 2.0)",
                "https://huggingface.co/PlantNet/mobilenetv4-conv-s-plantclef2024", "MODELO", "Identificación de especie"));
        refs.add(new SourceRef("MobileCLIP-S0 (Apple)", "https://huggingface.co/Xenova/mobileclip_s0", "MODELO",
                "Tipo de foto y especies no cubiertas por Pl@ntNet"));
        if (ev.vision().diseaseModelAvailable()) {
            refs.add(new SourceRef("Modelo de enfermedades de hoja entrenado con PlantVillage (Hughes y Salathé, 2015)",
                    "https://huggingface.co/onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX", "MODELO",
                    "Enfermedades de hoja"));
        }
        return refs;
    }

    static List<SourceRef> localSources(Evaluation ev) {
        List<SourceRef> refs = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        SpeciesInfo s = ev.kbSpecies();
        if (s != null) {
            for (SourceInfo src : s.sources()) {
                String url = src.searchLink(s.scientificName().replace(" spp.", ""));
                if (url != null && seen.add(url)) refs.add(new SourceRef(src.name(), url, "BASE_LOCAL", "Ficha de " + s.scientificName()));
            }
        }
        for (ProblemMatch m : ev.problems().stream().limit(4).toList()) {
            String term = searchTerm(m.problem().causalAgent(), m.problem().name());
            for (SourceInfo src : m.problem().sources()) {
                String url = src.searchLink(term);
                if (url != null && seen.add(url)) refs.add(new SourceRef(src.name(), url, "BASE_LOCAL", "Ficha: " + m.problem().name()));
            }
        }
        List<SourceRef> out = new ArrayList<>(refs.size() > 8 ? refs.subList(0, 8) : refs);
        out.addAll(modelSources(ev));
        return out;
    }

    // ---------------------------------------------------------------- informes

    static String identificationLine(AnalysisResult r) {
        AnalysisResult.Identification id = r.identification();
        if (id.candidates().isEmpty()) return "Especie no identificada (información insuficiente)";
        AnalysisResult.Candidate best = id.candidates().get(0);
        String name = best.inKnowledgeBase() ? best.commonName() + " (" + best.scientificName() + ")"
                : best.scientificName() + " (no registrada en la base local)";
        if ("PROBABLE".equals(id.status())) return "Probablemente " + name;
        return "Incierta. Posibles: " + String.join(", ", id.candidates().stream()
                .map(c -> c.inKnowledgeBase() ? c.commonName() + " (" + c.scientificName() + ")" : c.scientificName()).toList());
    }

    static QuickReport quick(AnalysisResult r, List<String> notices) {
        AnalysisResult.Identification id = r.identification();
        String summary = id.statusLabel() + ". " + r.health().label() + ": " + r.health().rationale();
        if (!r.causes().isEmpty()) {
            summary += ("SOSPECHADA".equals(r.causes().get(0).status()) ? " Problema sospechado: " : " Posible causa a vigilar: ")
                    + r.causes().get(0).name() + ".";
        }
        return new QuickReport(r.analysisId(), Instant.now(), identificationLine(r),
                id.candidates().isEmpty() ? null : id.candidates().get(0).scientificName(), r.health(), summary,
                r.symptoms().stream().map(AnalysisResult.Symptom::description).toList(),
                r.causes().size() > 3 ? r.causes().subList(0, 3) : r.causes(), r.mainRecommendation(), r.sources(), notices,
                id.status(), REPORT_METHOD);
    }

    private static String suffix(List<SourceInfo> sources) {
        return sources.isEmpty() ? "" : " (referencias: " + String.join(", ", sources.stream().map(SourceInfo::code).toList()) + ")";
    }

    static CompleteReport complete(AnalysisResult r, Evaluation ev, List<Evidence> external, List<SourceStatus> statuses,
                                   List<String> notices) {
        SpeciesInfo s = ev.kbSpecies();
        Map<String, SourceRef> refs = new LinkedHashMap<>();
        Map<String, String> byKnowledge = new LinkedHashMap<>();
        int n = 1;
        if (s != null) {
            refs.put("S" + n++, new SourceRef("Base local VERDANT — ficha de " + s.scientificName() + suffix(s.sources()),
                    bestLink(s.sources(), s.scientificName().replace(" spp.", "")), "BASE_LOCAL", null));
        }
        for (ProblemMatch m : ev.problems()) {
            String sid = "S" + n++;
            byKnowledge.put(m.problem().id(), sid);
            refs.put(sid, new SourceRef("Base local VERDANT — " + m.problem().name() + suffix(m.problem().sources()),
                    bestLink(m.problem().sources(), searchTerm(m.problem().causalAgent(), m.problem().name())), "BASE_LOCAL", null));
        }
        for (Evidence e : external) {
            refs.put("S" + n++, new SourceRef(e.sourceName() + " — " + e.title().replaceFirst("^[A-Z]+: ", ""), e.url(), "API",
                    "Consultada en tiempo real durante este análisis"));
        }
        for (SourceRef m : modelSources(ev)) refs.put("S" + n++, m);
        List<CompleteReport.Differential> differential = new ArrayList<>();
        for (AnalysisResult.Cause c : r.causes()) {
            String sid = c.knowledgeId() == null ? null : byKnowledge.get(c.knowledgeId());
            SourceRef ref = sid == null ? null : refs.get(sid);
            differential.add(new CompleteReport.Differential(c.name(), c.type(), c.typeLabel(), c.causalAgent(), c.likelihood(),
                    c.status(), c.evidence(), c.toConfirm(), ref == null ? List.of() : List.of("[" + sid + "] " + ref.name())));
        }
        List<String> treatments = new ArrayList<>();
        List<String> prevention = new ArrayList<>();
        ProblemInfo top = r.causes().isEmpty() ? null : problemById(ev, r.causes().get(0).knowledgeId());
        if (top != null) {
            boolean suspected = "SOSPECHADA".equals(r.causes().get(0).status());
            for (String x : sentences(top.treatment(), 4)) treatments.add(suspected ? x : "Si se confirma " + lower(top.name()) + ": " + x);
            prevention.addAll(sentences(top.prevention(), 3));
        }
        if (s != null && s.growingConditions() != null && prevention.size() < 5) {
            prevention.add("Condiciones de cultivo de " + lower(s.commonName()) + ": " + firstSentence(s.growingConditions()));
        }
        String summary = r.identification().statusLabel() + ": " + identificationLine(r) + ". Estado: "
                + r.health().label().toLowerCase() + ". " + (differential.isEmpty()
                ? ("INDETERMINADO".equals(r.health().status()) ? "Las fotos no permiten evaluar la salud con seguridad."
                        : "No se detectaron enfermedades ni plagas en las fotos.")
                : ("SOSPECHADA".equals(differential.get(0).status()) ? "Problema sospechado: " : "Posible causa a vigilar: ")
                        + differential.get(0).name() + ".");
        AnalysisResult.Candidate best = r.identification().candidates().isEmpty() ? null : r.identification().candidates().get(0);
        String characteristics = s != null
                ? trim((nz(s.description(), "") + " " + nz(s.morphology(), "") + " " + nz(s.leaves(), "")).trim(), 700)
                : best != null ? best.scientificName() + ", familia " + best.family() + ". Especie sin ficha en la base local de VERDANT." : null;
        return new CompleteReport(r.analysisId(), Instant.now(), r.identification(), characteristics, r.health(), r.symptoms(),
                summary, differential, differential.isEmpty() ? null : "Las enfermedades sospechadas proceden del modelo de hojas "
                + "y las hipótesis, del análisis de color contrastado con las fichas de la base local. Ninguna se da por confirmada: "
                + "la confirmación requiere examen presencial o de laboratorio.", r.mainRecommendation(),
                limit(treatments, 5), limit(prevention, 5), r.requestedPhotos(), List.copyOf(refs.values()), statuses, notices,
                REPORT_METHOD);
    }

    /** Términos para la consulta a GBIF y POWO: especie identificada y agentes causales sospechados. */
    static List<List<String>> externalTerms(Evaluation ev) {
        List<String> plants = ev.id().candidates().stream().limit(2).map(c -> c.scientificName().replace(" spp.", "")).toList();
        Set<String> agents = new LinkedHashSet<>();
        for (ProblemMatch m : ev.problems().stream().limit(3).toList()) {
            String a = m.problem().causalAgent();
            if (a != null && a.matches("^[A-Z][a-z]+ [a-z]+.*") && !a.contains(",")) {
                String[] p = a.split("\\s+");
                agents.add(p[0] + " " + p[1]);
            }
        }
        return List.of(plants, new ArrayList<>(agents));
    }

    // ---------------------------------------------------------------- utilidades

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

    private static List<String> sentences(String text, int max) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String s : text.split("(?<=\\.)\\s+")) {
            if (s.isBlank()) continue;
            out.add(s.trim());
            if (out.size() == max) break;
        }
        return out;
    }

    static String firstSentence(String text) {
        if (text == null || text.isBlank()) return null;
        int i = text.indexOf(". ");
        return i > 0 ? text.substring(0, i + 1) : text.trim();
    }

    private static List<String> limit(List<String> l, int n) {
        return l.size() > n ? List.copyOf(l.subList(0, n)) : l;
    }

    private static String lower(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    static String pct(double x) {
        return Math.round(x * 100) + " %";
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
