package ai.verdant.analysis;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import tools.jackson.databind.ObjectMapper;

/**
 * Catálogo de la observación guiada: rasgos morfológicos (clave de identificación),
 * síntomas, ubicaciones y contexto. Los "terms" de cada síntoma son las mismas
 * palabras clave registradas en las fichas de enfermedades y plagas de la base local,
 * de modo que lo que marca el usuario se compara directamente con esas fichas.
 */
@Component
public class ObservationCatalog {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Option(String code, String label) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Trait(String code, String label, String help, List<Option> options) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SymptomItem(String code, String label, List<String> terms, String category, String severity,
                              String hint) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SymptomGroup(String group, List<SymptomItem> items) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TermOption(String code, String label, List<String> terms) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Catalog(int version, List<Trait> traits, List<SymptomGroup> symptomGroups,
                          List<TermOption> locations, List<TermOption> context, List<Option> extent) { }

    private final Catalog catalog;
    private final Map<String, Trait> traits = new LinkedHashMap<>();
    private final Map<String, SymptomItem> symptoms = new LinkedHashMap<>();
    private final Map<String, TermOption> locations = new LinkedHashMap<>();
    private final Map<String, TermOption> context = new LinkedHashMap<>();

    public ObservationCatalog(ObjectMapper mapper) throws IOException {
        try (InputStream in = new ClassPathResource("catalog/observation-catalog.json").getInputStream()) {
            this.catalog = mapper.readValue(in, Catalog.class);
        }
        catalog.traits().forEach(t -> traits.put(t.code(), t));
        catalog.symptomGroups().forEach(g -> g.items().forEach(i -> symptoms.put(i.code(), i)));
        catalog.locations().forEach(l -> locations.put(l.code(), l));
        catalog.context().forEach(c -> context.put(c.code(), c));
    }

    public Catalog catalog() {
        return catalog;
    }

    public Optional<Trait> trait(String code) {
        return Optional.ofNullable(traits.get(code));
    }

    public Optional<SymptomItem> symptom(String code) {
        return Optional.ofNullable(symptoms.get(code));
    }

    public Optional<TermOption> location(String code) {
        return Optional.ofNullable(locations.get(code));
    }

    public Optional<TermOption> context(String code) {
        return Optional.ofNullable(context.get(code));
    }

    public List<SymptomItem> allSymptoms() {
        return List.copyOf(symptoms.values());
    }

    /** Etiqueta legible de una opción de rasgo: "Tipo de hoja: Compuesta (varios folíolos)". */
    public String traitLabel(String traitCode, String optionCode) {
        Trait t = traits.get(traitCode);
        if (t == null) return traitCode + ": " + optionCode;
        String opt = t.options().stream().filter(o -> o.code().equals(optionCode)).map(Option::label)
                .findFirst().orElse(optionCode);
        return t.label() + ": " + opt;
    }

    public String optionLabel(String traitCode, String optionCode) {
        Trait t = traits.get(traitCode);
        if (t == null) return optionCode;
        return t.options().stream().filter(o -> o.code().equals(optionCode)).map(Option::label)
                .findFirst().orElse(optionCode);
    }
}
