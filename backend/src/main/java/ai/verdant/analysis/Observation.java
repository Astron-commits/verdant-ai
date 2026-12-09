package ai.verdant.analysis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Observación guiada enviada junto con las fotografías. Todo es opcional; los
 * códigos se validan contra {@link ObservationCatalog} y los desconocidos se descartan.
 *
 * @param declaredSpeciesId especie que el usuario cree que es (id de la base local), o null si no lo sabe
 * @param traits            rasgos morfológicos: código de rasgo → código de opción
 * @param symptoms          códigos de síntomas observados
 * @param locations         dónde aparecen los síntomas
 * @param context           condiciones recientes (riego, sol, frío…)
 * @param extent            extensión: pocas, varias, toda
 * @param noSymptoms        el usuario indica que no ve síntomas
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Observation(Long declaredSpeciesId, Map<String, String> traits, List<String> symptoms,
                          List<String> locations, List<String> context, String extent, Boolean noSymptoms) {

    public static Observation empty() {
        return new Observation(null, Map.of(), List.of(), List.of(), List.of(), null, false);
    }

    /** Devuelve una copia que solo contiene códigos válidos del catálogo (y sin duplicados). */
    public Observation sanitized(ObservationCatalog catalog) {
        Map<String, String> t = new LinkedHashMap<>();
        if (traits != null) {
            traits.forEach((k, v) -> {
                if (k == null || v == null) return;
                catalog.trait(k).filter(tr -> tr.options().stream().anyMatch(o -> o.code().equals(v)))
                        .ifPresent(tr -> t.put(k, v));
            });
        }
        List<String> s = filter(symptoms, code -> catalog.symptom(code).isPresent(), 25);
        List<String> l = filter(locations, code -> catalog.location(code).isPresent(), 10);
        List<String> c = filter(context, code -> catalog.context(code).isPresent(), 10);
        String e = extent != null && catalog.catalog().extent().stream().anyMatch(o -> o.code().equals(extent))
                ? extent : null;
        boolean none = Boolean.TRUE.equals(noSymptoms) && s.isEmpty();
        Long species = declaredSpeciesId != null && declaredSpeciesId > 0 ? declaredSpeciesId : null;
        return new Observation(species, t, s, l, c, e, none);
    }

    /** Siempre definido tras {@link #sanitized}. */
    public boolean noSymptomsReported() {
        return Boolean.TRUE.equals(noSymptoms);
    }

    public boolean isEmpty() {
        return declaredSpeciesId == null && (traits == null || traits.isEmpty())
                && (symptoms == null || symptoms.isEmpty()) && !Boolean.TRUE.equals(noSymptoms);
    }

    private static List<String> filter(List<String> in, java.util.function.Predicate<String> ok, int max) {
        if (in == null) return List.of();
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String code : in) {
            if (code != null && ok.test(code)) out.add(code);
            if (out.size() == max) break;
        }
        return new ArrayList<>(out);
    }
}
