package ai.verdant.vision;

import java.util.List;
import java.util.Map;

/**
 * Lo que los modelos de reconocimiento ven en cada foto, sin interpretar. Mismo formato que la edición del
 * navegador (frontend/src/types.ts): se guarda con el análisis para regenerar los informes.
 *
 * @param kbInClef especies de la base local que Pl@ntNet puede reconocer (las demás se buscan con MobileCLIP)
 */
public record VisualFindings(List<PhotoVision> photos, List<String> models, boolean diseaseModelAvailable,
                             List<String> kbInClef) {

    public record Organ(String code, double prob) { }

    public record ClefPrediction(String species, String genus, String family, double prob) { }

    public record ClipPrediction(String key, String kb, String es, double prob) { }

    public record DiseasePrediction(int index, double prob) { }

    public record Family(String family, double prob) { }

    /**
     * @param organs  qué muestra la foto según MobileCLIP (hoja, flor, persona…), de mayor a menor probabilidad
     * @param clefKb  masa de probabilidad de Pl@ntNet por especie de la base local (solo si es al menos 0,01)
     * @param disease resultado principal del modelo de hojas (solo si la foto muestra hojas de cerca)
     */
    public record PhotoVision(int slot, List<Organ> organs, List<ClefPrediction> clef, Map<String, Double> clefKb,
                              Family topFamily, List<ClipPrediction> clip, DiseasePrediction disease,
                              List<DiseasePrediction> diseaseTop3) { }
}
