package ai.verdant.vision;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

import org.springframework.core.io.ClassPathResource;

import tools.jackson.databind.json.JsonMapper;

/**
 * Las 38 clases del modelo de hojas PlantVillage, en el orden del modelo, con su cultivo, nombre en español y la
 * ficha equivalente de la base local. Se generan desde frontend/src/engine/diseaseLabels.ts (misma fuente).
 */
public final class DiseaseLabels {

    public record Label(String crop, String cropEs, String kbSpecies, String family, String name, boolean healthy,
                        String kbProblem) { }

    public record Model(String url, String name) { }

    record File(Model model, List<Label> labels) { }

    private static final File DATA = load();

    private DiseaseLabels() { }

    private static File load() {
        try (InputStream in = new ClassPathResource("vision/disease-labels.json").getInputStream()) {
            return JsonMapper.builder().build().readValue(in, File.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static List<Label> all() {
        return DATA.labels();
    }

    public static Label get(int index) {
        return index >= 0 && index < DATA.labels().size() ? DATA.labels().get(index) : null;
    }

    public static int indexOf(String name) {
        for (int i = 0; i < DATA.labels().size(); i++) if (DATA.labels().get(i).name().equals(name)) return i;
        return -1;
    }

    public static Model model() {
        return DATA.model();
    }
}
