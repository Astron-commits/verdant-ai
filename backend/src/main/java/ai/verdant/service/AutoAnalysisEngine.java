package ai.verdant.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;

import ai.verdant.analysis.ImageFeatures;
import ai.verdant.analysis.ObservationCatalog;
import ai.verdant.knowledge.KnowledgeRetrievalService;
import ai.verdant.knowledge.KnowledgeSnapshots.ProblemInfo;
import ai.verdant.knowledge.KnowledgeSnapshots.SpeciesInfo;
import ai.verdant.knowledge.TextMatcher;
import ai.verdant.vision.DiseaseLabels;
import ai.verdant.vision.DiseaseLabels.Label;
import ai.verdant.vision.VisualFindings;
import ai.verdant.vision.VisualFindings.ClefPrediction;
import ai.verdant.vision.VisualFindings.ClipPrediction;
import ai.verdant.vision.VisualFindings.Organ;
import ai.verdant.vision.VisualFindings.PhotoVision;

/**
 * Motor de análisis automático: interpreta lo que los modelos de visión ven en las fotos y el análisis de color,
 * y lo contrasta con la base de conocimiento botánica. El usuario solo aporta las fotografías. Es el mismo
 * algoritmo que frontend/src/engine/analysis.ts (mismos umbrales). Determinista: mismos hallazgos, mismo
 * resultado. Nunca da una identificación por confirmada: el máximo es «probable».
 */
@Component
public class AutoAnalysisEngine {

    /** Probabilidad mínima de que una foto muestre una planta (suma de hoja, flor, fruto, planta, árbol y jardín). */
    public static final double PLANT_PHOTO_MIN = 0.35;
    public static final double PROBABLE_MIN = 0.55;
    public static final double UNCERTAIN_MIN = 0.25;
    /** Confianza mínima del modelo de hojas para tener en cuenta su resultado. */
    public static final double DISEASE_MIN = 0.8;
    /** Si Pl@ntNet atribuye al menos esta masa a otra familia, el resultado del modelo de hojas se descarta. */
    public static final double FAMILY_CONTRADICTION = 0.5;
    /** Probabilidad de Pl@ntNet a partir de la cual una foto muestra «con seguridad» una especie. */
    public static final double CLEF_CONFIDENT = 0.5;

    public static final String INSUFFICIENT_MESSAGE = "Las fotografías no permiten identificar con suficiente precisión "
            + "la especie o evaluar completamente su estado de salud. Intenta subir una imagen más clara o una "
            + "fotografía desde otro ángulo.";

    static final Set<String> PLANT_ORGANS = Set.of("HOJA", "FLOR", "FRUTO", "PLANTA", "ARBOL", "JARDIN");
    static final Map<String, String> ORGAN_ES = Map.ofEntries(
            Map.entry("HOJA", "hojas de cerca"), Map.entry("FLOR", "flor"), Map.entry("FRUTO", "fruto"),
            Map.entry("PLANTA", "planta completa"), Map.entry("ARBOL", "árbol"), Map.entry("JARDIN", "jardín"),
            Map.entry("PERSONA", "persona"), Map.entry("EDIFICIO", "edificio"), Map.entry("ANIMAL", "animal"),
            Map.entry("OBJETO", "objeto"), Map.entry("BORROSA", "imagen borrosa u oscura"));

    public record PhotoCheck(int slot, double plantProb, String organ, double organProb, boolean isPlant) { }

    public record AutoCandidate(SpeciesInfo kb, String scientificName, String commonName, String family, String genus,
                                double score, String source, List<String> evidence) { }

    /** status: PROBABLE, INCIERTA o INSUFICIENTE. */
    public record AutoIdentification(String status, String explanation, List<AutoCandidate> candidates) { }

    public record DetectedDisease(int slot, Label label, double prob, ProblemInfo problem) { }

    /** origin: MODELO (modelo de hojas) o COLOR (análisis de color contrastado con las fichas). */
    public record ProblemMatch(ProblemInfo problem, double score, List<String> matchedTerms, boolean linked,
                               String origin, Double prob, List<Integer> slots) { }

    public record Evaluation(List<ImageFeatures> images, VisualFindings vision, List<PhotoCheck> checks,
                             AutoIdentification id, SpeciesInfo kbSpecies, List<DetectedDisease> detected,
                             List<String> rejected, DetectedDisease healthyLeaf, List<ProblemMatch> problems,
                             List<DetectedDisease> extraCauses) { }

    private final KnowledgeRetrievalService knowledge;
    private final ObservationCatalog vocabulary;

    /**
     * @param vocabulary vocabulario de síntomas de la base (catalog/observation-catalog.json): solo se usa para
     *                   traducir los signos de color medidos a los términos de las fichas, nunca para preguntar.
     */
    public AutoAnalysisEngine(KnowledgeRetrievalService knowledge, ObservationCatalog vocabulary) {
        this.knowledge = knowledge;
        this.vocabulary = vocabulary;
    }

    public Evaluation evaluate(List<ImageFeatures> images, VisualFindings vision) {
        List<PhotoCheck> checks = checkPhotos(vision);
        AutoIdentification id = identify(vision, checks);
        SpeciesInfo kbSpecies = "PROBABLE".equals(id.status()) && !id.candidates().isEmpty() ? id.candidates().get(0).kb() : null;
        List<String> rejected = new ArrayList<>();
        List<DetectedDisease> detected = acceptedDiseases(vision, id, rejected);
        List<DetectedDisease> sick = detected.stream().filter(d -> !d.label().healthy())
                .sorted(Comparator.comparingDouble(DetectedDisease::prob).reversed()).toList();
        DetectedDisease healthyLeaf = detected.stream().filter(d -> d.label().healthy())
                .max(Comparator.comparingDouble(DetectedDisease::prob)).orElse(null);
        List<ProblemMatch> problems = new ArrayList<>();
        List<DetectedDisease> extra = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (DetectedDisease d : sick) {
            String key = d.problem() != null ? d.problem().id() : d.label().name();
            if (!seen.add(key)) continue;
            if (d.problem() != null) {
                boolean linked = kbSpecies == null || d.problem().speciesIds().contains(kbSpecies.id());
                problems.add(new ProblemMatch(d.problem(), 10 + d.prob() * 10, List.of(), linked, "MODELO", d.prob(),
                        List.of(d.slot())));
            } else {
                extra.add(d);
            }
        }
        Set<Long> hostIds = new LinkedHashSet<>();
        Set<String> genera = new LinkedHashSet<>();
        List<AutoCandidate> hostCands = "PROBABLE".equals(id.status()) ? id.candidates().stream().limit(1).toList() : id.candidates();
        for (AutoCandidate c : hostCands) {
            if (c.kb() != null) hostIds.add(c.kb().id());
            genera.add(TextMatcher.normalize(c.genus()));
        }
        for (ProblemMatch m : matchColorSigns(images, hostIds, genera)) {
            if (problems.stream().noneMatch(x -> x.problem().id().equals(m.problem().id()))) problems.add(m);
        }
        return new Evaluation(images, vision, checks, id, kbSpecies, detected, rejected, healthyLeaf, problems, extra);
    }

    static List<PhotoCheck> checkPhotos(VisualFindings v) {
        List<PhotoCheck> out = new ArrayList<>();
        for (PhotoVision p : v.photos()) {
            double plant = p.organs().stream().filter(o -> PLANT_ORGANS.contains(o.code())).mapToDouble(Organ::prob).sum();
            Organ top = p.organs().isEmpty() ? new Organ("OBJETO", 0) : p.organs().get(0);
            out.add(new PhotoCheck(p.slot(), plant, top.code(), top.prob(), plant >= PLANT_PHOTO_MIN));
        }
        return out;
    }

    // ------------------------------------------------------------------ identificación

    private static final class Score {
        double score;
        final List<String> evidence = new ArrayList<>();
        final Set<String> sources = new LinkedHashSet<>();
    }

    AutoIdentification identify(VisualFindings v, List<PhotoCheck> checks) {
        Set<Integer> plantSlots = new HashSet<>();
        for (PhotoCheck c : checks) if (c.isPlant()) plantSlots.add(c.slot());
        List<PhotoVision> plant = v.photos().stream().filter(p -> plantSlots.contains(p.slot())).toList();
        if (plant.isEmpty()) {
            List<String> seen = checks.stream().map(c -> "foto " + c.slot() + ": " + ORGAN_ES.getOrDefault(c.organ(), c.organ())).toList();
            return new AutoIdentification("INSUFICIENTE",
                    "No se reconoce una planta en las fotografías (" + String.join("; ", seen) + "). " + INSUFFICIENT_MESSAGE, List.of());
        }
        int n = plant.size();
        List<SpeciesInfo> species = knowledge.allSpecies();
        Set<String> inClef = new LinkedHashSet<>(v.kbInClef());
        Map<String, Score> scores = new LinkedHashMap<>();
        java.util.function.BiConsumer<String, Object[]> add = (kb, a) -> {
            double value = (double) a[0];
            Score e = scores.computeIfAbsent(kb, k -> new Score());
            if (value > e.score) e.score = value;
            if (value >= 0.1) {
                e.evidence.add((String) a[2]);
                e.sources.add((String) a[1]);
            }
        };
        // Una foto en la que Pl@ntNet está seguro basta, salvo que otra foto muestre con seguridad otra especie.
        java.util.function.BiPredicate<Integer, Predicate<PhotoVision>> contradicts = (bestSlot, same) -> plant.stream()
                .anyMatch(p -> p.slot() != bestSlot && topClefProb(p) >= CLEF_CONFIDENT && !same.test(p));
        // Pl@ntNet (especies de la base local que cubre)
        for (String kb : inClef) {
            double[] per = plant.stream().mapToDouble(p -> p.clefKb().getOrDefault(kb, 0.0)).toArray();
            int bi = argMax(per);
            int slot = plant.get(bi).slot();
            double m = contradicts.test(slot, p -> p.clefKb().getOrDefault(kb, 0.0) >= CLEF_CONFIDENT) ? mean(per) : per[bi];
            add.accept(kb, new Object[] {m, "Pl@ntNet",
                "Pl@ntNet (PlantCLEF 2024) asigna " + pct(per[bi]) + " a esta especie en la foto " + slot});
        }
        // MobileCLIP (especies de la base local que Pl@ntNet no cubre)
        for (SpeciesInfo s : species) {
            if (inClef.contains(s.scientificName())) continue;
            double[] per = plant.stream().mapToDouble(p -> p.clip().stream().filter(c -> s.scientificName().equals(c.kb()))
                    .mapToDouble(ClipPrediction::prob).findFirst().orElse(0)).toArray();
            int bi = argMax(per);
            if (per[bi] <= 0) continue;
            add.accept(s.scientificName(), new Object[] {mean(per) * 0.85, "MobileCLIP",
                "MobileCLIP encuentra la foto " + plant.get(bi).slot() + " parecida a «" + s.commonName().toLowerCase()
                    + "» (" + pct(per[bi]) + ")"});
        }
        // Modelo de hojas: el cultivo que reconoce también es una pista de especie
        for (PhotoVision p : plant) {
            if (p.disease() == null || p.disease().prob() < DISEASE_MIN) continue;
            Label lbl = DiseaseLabels.get(p.disease().index());
            if (lbl == null || lbl.kbSpecies() == null) continue;
            boolean contradicted = p.topFamily() != null && p.topFamily().prob() >= FAMILY_CONTRADICTION
                    && !p.topFamily().family().equals(lbl.family());
            if (contradicted) continue;
            add.accept(lbl.kbSpecies(), new Object[] {p.disease().prob() * 0.7 / n, "Modelo de hojas",
                "El modelo de hojas reconoce una hoja de " + lbl.cropEs().toLowerCase() + " en la foto " + p.slot()
                    + " (" + pct(p.disease().prob()) + ")"});
        }
        List<AutoCandidate> kbCands = new ArrayList<>();
        scores.forEach((kb, e) -> {
            SpeciesInfo s = species.stream().filter(x -> x.scientificName().equals(kb)).findFirst().orElse(null);
            if (s == null || e.score < 0.1) return;
            double bonus = e.sources.size() > 1 ? 0.1 : 0;
            kbCands.add(new AutoCandidate(s, s.scientificName(), s.commonName(), s.family(), s.genus(),
                    Math.min(0.99, e.score + bonus), String.join(" + ", e.sources), List.copyOf(e.evidence)));
        });
        kbCands.sort(Comparator.comparingDouble(AutoCandidate::score).reversed());
        // Mejor especie de Pl@ntNet que no está en la base local
        record Ext(double[] acc, int[] slot, String genus, String family) { }
        Map<String, Ext> ext = new LinkedHashMap<>();
        for (PhotoVision p : plant) {
            for (ClefPrediction c : p.clef()) {
                Ext e = ext.computeIfAbsent(c.species(), k -> new Ext(new double[2], new int[] {p.slot()}, c.genus(), c.family()));
                e.acc()[0] += c.prob();
                if (c.prob() > e.acc()[1]) {
                    e.acc()[1] = c.prob();
                    e.slot()[0] = p.slot();
                }
            }
        }
        List<AutoCandidate> extCands = new ArrayList<>();
        ext.forEach((sp, e) -> {
            String bin = binomial(sp);
            String g = sp.split(" ")[0];
            boolean inKb = species.stream().anyMatch(s -> s.scientificName().equals(bin)
                    || (s.scientificName().endsWith("spp.") && s.genus().equals(g)));
            if (inKb) return;
            double score = contradicts.test(e.slot()[0], p -> !p.clef().isEmpty() && p.clef().get(0).species().equals(sp))
                    ? e.acc()[0] / n : e.acc()[1];
            extCands.add(new AutoCandidate(null, bin, bin, e.family(), e.genus(), score, "Pl@ntNet",
                    List.of("Pl@ntNet (PlantCLEF 2024) asigna " + pct(e.acc()[1]) + " a " + sp + " en la foto " + e.slot()[0])));
        });
        extCands.sort(Comparator.comparingDouble(AutoCandidate::score).reversed());

        AutoCandidate topKb = kbCands.isEmpty() ? null : kbCands.get(0);
        AutoCandidate topExt = extCands.isEmpty() ? null : extCands.get(0);
        if (topKb != null && topKb.score() >= PROBABLE_MIN && (topExt == null || topKb.score() >= topExt.score())) {
            List<AutoCandidate> c = new ArrayList<>(List.of(topKb));
            kbCands.stream().skip(1).limit(2).filter(x -> x.score() >= UNCERTAIN_MIN / 2).forEach(c::add);
            return new AutoIdentification("PROBABLE", describe(topKb) + " es la especie más compatible con las fotos ("
                    + pct(topKb.score()) + "). " + String.join("; ", topKb.evidence()) + ". "
                    + "Es una identificación automática: compárala con la ficha botánica antes de darla por segura.", c);
        }
        if (topExt != null && topExt.score() >= PROBABLE_MIN && (topKb == null || topExt.score() > topKb.score())) {
            List<AutoCandidate> c = new ArrayList<>(List.of(topExt));
            kbCands.stream().limit(2).filter(x -> x.score() >= UNCERTAIN_MIN).forEach(c::add);
            return new AutoIdentification("PROBABLE", describe(topExt) + " es la especie más compatible con las fotos ("
                    + pct(topExt.score()) + "). " + topExt.evidence().get(0) + ". "
                    + "Esta especie no está en la base local de VERDANT, así que no hay ficha de enfermedades ni cuidados específicos.", c);
        }
        List<AutoCandidate> pool = new ArrayList<>(kbCands);
        pool.addAll(extCands);
        pool = pool.stream().filter(c -> c.score() >= UNCERTAIN_MIN)
                .sorted(Comparator.comparingDouble(AutoCandidate::score).reversed()).limit(3).toList();
        if (!pool.isEmpty()) {
            return new AutoIdentification("INCIERTA", "Las fotos son compatibles con varias especies y ninguna destaca lo "
                    + "suficiente: " + String.join("; ", pool.stream().map(c -> describe(c) + " " + pct(c.score())).toList())
                    + ". Una foto más nítida de las hojas o de la flor ayudaría a distinguirlas.", pool);
        }
        return new AutoIdentification("INSUFICIENTE", INSUFFICIENT_MESSAGE, List.of());
    }

    // ------------------------------------------------------------------ enfermedades y signos

    /** Resultados del modelo de hojas que superan los filtros de confianza y de coherencia con la especie. */
    List<DetectedDisease> acceptedDiseases(VisualFindings v, AutoIdentification id, List<String> rejected) {
        List<DetectedDisease> out = new ArrayList<>();
        AutoCandidate top = "PROBABLE".equals(id.status()) && !id.candidates().isEmpty() ? id.candidates().get(0) : null;
        for (PhotoVision p : v.photos()) {
            if (p.disease() == null) continue;
            Label lbl = DiseaseLabels.get(p.disease().index());
            if (lbl == null) continue;
            if (p.disease().prob() < DISEASE_MIN) {
                rejected.add("foto " + p.slot() + ": el modelo de hojas no está seguro (" + pct(p.disease().prob()) + ")");
                continue;
            }
            if (p.topFamily() != null && p.topFamily().prob() >= FAMILY_CONTRADICTION && !p.topFamily().family().equals(lbl.family())) {
                rejected.add("foto " + p.slot() + ": el modelo de hojas sugiere " + lbl.cropEs().toLowerCase()
                        + ", pero Pl@ntNet ve otra familia (" + p.topFamily().family() + ")");
                continue;
            }
            if (top != null && !top.family().equals(lbl.family())) {
                rejected.add("foto " + p.slot() + ": el modelo de hojas sugiere " + lbl.cropEs().toLowerCase()
                        + ", que no coincide con la especie identificada");
                continue;
            }
            out.add(new DetectedDisease(p.slot(), lbl, p.disease().prob(), problemByName(lbl.kbProblem())));
        }
        return out;
    }

    ProblemInfo problemByName(String prefix) {
        if (prefix == null) return null;
        return knowledge.problems().stream().filter(p -> p.name().startsWith(prefix)).findFirst().orElse(null);
    }

    /** Busca en la base local los problemas cuyos síntomas coinciden con los signos de color detectados. */
    List<ProblemMatch> matchColorSigns(List<ImageFeatures> images, Set<Long> hostIds, Set<String> genera) {
        Set<String> codes = new LinkedHashSet<>();
        for (ImageFeatures f : images) for (ImageFeatures.Indicator i : f.indicators()) codes.addAll(i.relatedSymptoms());
        if (codes.isEmpty()) return List.of();
        Set<String> observed = new HashSet<>();
        for (String c : codes) vocabulary.symptom(c).ifPresent(item -> item.terms().forEach(t -> observed.addAll(TextMatcher.stems(t))));
        List<Integer> slots = images.stream().filter(f -> !f.indicators().isEmpty()).map(ImageFeatures::slot).toList();
        List<ProblemMatch> out = new ArrayList<>();
        for (ProblemInfo p : knowledge.problems()) {
            List<String> matched = new ArrayList<>();
            if (p.keywords() != null) {
                for (String k : p.keywords().split(",")) {
                    Set<String> ks = TextMatcher.stems(k);
                    if (!ks.isEmpty() && observed.containsAll(ks)) matched.add(k.trim());
                }
            }
            if (matched.size() < 2) continue;
            boolean linked = p.speciesIds().stream().anyMatch(hostIds::contains)
                    || (p.hostsNote() != null && genera.stream().anyMatch(g -> TextMatcher.normalize(p.hostsNote()).contains(g)));
            if (!hostIds.isEmpty() && !p.speciesIds().isEmpty() && !linked) continue;
            out.add(new ProblemMatch(p, matched.size() * 2 + (linked ? 2.5 : 0), matched, linked, "COLOR", null, slots));
        }
        out.sort(Comparator.comparingDouble(ProblemMatch::score).reversed());
        return out.size() > 2 ? List.copyOf(out.subList(0, 2)) : out;
    }

    // ------------------------------------------------------------------ utilidades

    private static double topClefProb(PhotoVision p) {
        return p.clef().isEmpty() ? 0 : p.clef().get(0).prob();
    }

    private static int argMax(double[] v) {
        int b = 0;
        for (int i = 1; i < v.length; i++) if (v[i] > v[b]) b = i;
        return b;
    }

    private static double mean(double[] v) {
        double s = 0;
        for (double x : v) s += x;
        return v.length == 0 ? 0 : s / v.length;
    }

    static String pct(double x) {
        return Math.round(x * 100) + " %";
    }

    static String binomial(String s) {
        String t = s.replaceAll("\\s+", " ").replace("× ", "×");
        String[] parts = t.split(" ");
        String b = parts.length >= 2 ? parts[0] + " " + parts[1] : t;
        return b.replace("×", "× ");
    }

    private static String describe(AutoCandidate c) {
        return c.kb() != null ? c.commonName() + " (" + c.scientificName() + ")" : c.scientificName() + " (familia " + c.family() + ")";
    }
}
