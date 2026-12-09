package ai.verdant.analysis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import ai.verdant.knowledge.KnowledgeSnapshots.SpeciesInfo;

/**
 * Clave de identificación por rasgos: compara los rasgos morfológicos que indica el
 * usuario con los rasgos registrados en cada ficha de la base local. Es una clave
 * botánica simplificada (como las claves dicotómicas de campo), no reconocimiento
 * automático de imágenes.
 */
@Component
public class SpeciesKeyMatcher {

    public enum Status {
        CONFIRMADA("Identificación confirmada por información suficiente"),
        PROBABLE("Identificación probable"),
        INCIERTA("Identificación incierta"),
        INSUFICIENTE("Información insuficiente para identificar");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** Resultado de comparar los rasgos observados con una ficha. */
    public record SpeciesScore(SpeciesInfo species, int matches, int mismatches, int unknown, List<String> matched,
                               List<String> conflicts, boolean declared) {
        public double net() {
            return matches - 1.5 * mismatches;
        }

        /** Proporción de rasgos comparables que coinciden (0-1). */
        public double compatibility() {
            int comparable = matches + mismatches;
            return comparable == 0 ? 0 : (double) matches / comparable;
        }
    }

    public record KeyResult(Status status, String explanation, List<SpeciesScore> candidates, int answeredTraits) { }

    static final int MIN_TRAITS_CONFIRM = 2;
    static final int MIN_TRAITS_PROBABLE = 4;

    private final ObservationCatalog catalog;

    public SpeciesKeyMatcher(ObservationCatalog catalog) {
        this.catalog = catalog;
    }

    public KeyResult identify(Observation obs, List<SpeciesInfo> all) {
        Map<String, String> traits = obs.traits() == null ? Map.of() : obs.traits();
        int answered = traits.size();
        List<SpeciesScore> scores = new ArrayList<>();
        for (SpeciesInfo s : all) scores.add(score(s, traits, obs.declaredSpeciesId() != null && s.id() == obs.declaredSpeciesId()));
        scores.sort(Comparator.comparingDouble(SpeciesScore::net).reversed()
                .thenComparing(SpeciesScore::unknown)
                .thenComparing(sc -> sc.species().commonName()));

        Optional<SpeciesScore> declared = scores.stream().filter(SpeciesScore::declared).findFirst();
        if (declared.isPresent()) {
            SpeciesScore d = declared.get();
            String name = d.species().commonName() + " (" + d.species().scientificName() + ")";
            if (d.mismatches() > 0) {
                List<SpeciesScore> alternatives = scores.stream().filter(sc -> !sc.declared() && sc.mismatches() == 0
                        && sc.matches() > 0).limit(2).toList();
                List<SpeciesScore> list = new ArrayList<>();
                list.add(d);
                list.addAll(alternatives);
                return new KeyResult(Status.INCIERTA, "Indicaste " + name + ", pero " + d.mismatches()
                        + (d.mismatches() == 1 ? " rasgo no coincide" : " rasgos no coinciden")
                        + " con su ficha botánica: " + String.join("; ", d.conflicts())
                        + ". Revisa esos rasgos o considera las especies alternativas.", list, answered);
            }
            if (d.matches() >= MIN_TRAITS_CONFIRM) {
                return new KeyResult(Status.CONFIRMADA, "Indicaste " + name + " y los " + d.matches()
                        + " rasgos que describiste coinciden con su ficha botánica, sin contradicciones.",
                        List.of(d), answered);
            }
            return new KeyResult(Status.PROBABLE, "Indicaste " + name + ". No hay contradicciones con su ficha, "
                    + "pero describe al menos " + MIN_TRAITS_CONFIRM + " rasgos (hoja, porte, flor o fruto) "
                    + "para confirmarla.", List.of(d), answered);
        }

        if (answered == 0) {
            return new KeyResult(Status.INSUFICIENTE, "No indicaste la especie ni rasgos de la planta. Las "
                    + "fotografías por sí solas no permiten identificarla: VERDANT no utiliza un modelo de "
                    + "reconocimiento de imágenes. Completa la observación guiada para obtener una identificación.",
                    List.of(), 0);
        }
        List<SpeciesScore> compatible = scores.stream().filter(sc -> sc.matches() > 0 && sc.net() > 0).toList();
        if (compatible.isEmpty()) {
            return new KeyResult(Status.INSUFICIENTE, "Ninguna especie de la base local coincide con los rasgos "
                    + "indicados. Puede tratarse de una especie que aún no está registrada.", List.of(), answered);
        }
        SpeciesScore top = compatible.get(0);
        double secondNet = compatible.size() > 1 ? compatible.get(1).net() : Double.NEGATIVE_INFINITY;
        boolean clearLead = top.net() - secondNet >= 2;
        if (answered >= MIN_TRAITS_PROBABLE && top.mismatches() == 0 && top.matches() >= MIN_TRAITS_PROBABLE
                && clearLead) {
            return new KeyResult(Status.PROBABLE, top.species().commonName() + " es la única especie de la base "
                    + "local que coincide con los " + top.matches() + " rasgos indicados sin contradicciones. "
                    + "Para confirmarla, compárala con su ficha o con un ejemplar identificado.",
                    compatible.stream().limit(3).toList(), answered);
        }
        String why = answered < MIN_TRAITS_PROBABLE
                ? "Con " + answered + (answered == 1 ? " rasgo" : " rasgos") + " no es posible distinguir entre "
                + "varias especies."
                : "Varias especies son compatibles con los rasgos indicados.";
        return new KeyResult(Status.INCIERTA, why + " Estas son las más compatibles de la base local; añade "
                + "rasgos (forma y borde de la hoja, flores, frutos) para afinar.", compatible.stream().limit(3).toList(),
                answered);
    }

    SpeciesScore score(SpeciesInfo s, Map<String, String> traits, boolean declared) {
        int matches = 0, mismatches = 0, unknown = 0;
        List<String> matched = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        Map<String, List<String>> known = s.traits() == null ? Map.of() : s.traits();
        for (Map.Entry<String, String> e : traits.entrySet()) {
            List<String> values = known.get(e.getKey());
            if (values == null || values.isEmpty()) {
                unknown++;
                continue;
            }
            if (values.contains(e.getValue())) {
                matches++;
                matched.add(catalog.traitLabel(e.getKey(), e.getValue()));
            } else {
                mismatches++;
                String expected = String.join(" o ", values.stream()
                        .map(v -> catalog.optionLabel(e.getKey(), v).toLowerCase()).toList());
                conflicts.add(catalog.traitLabel(e.getKey(), e.getValue()) + " (en la ficha: " + expected + ")");
            }
        }
        return new SpeciesScore(s, matches, mismatches, unknown, matched, conflicts, declared);
    }
}
