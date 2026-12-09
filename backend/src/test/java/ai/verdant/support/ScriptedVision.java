package ai.verdant.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ai.verdant.image.PreparedImage;
import ai.verdant.vision.DiseaseLabels;
import ai.verdant.vision.VisionAnalyzer;
import ai.verdant.vision.VisualFindings;
import ai.verdant.vision.VisualFindings.ClefPrediction;
import ai.verdant.vision.VisualFindings.DiseasePrediction;
import ai.verdant.vision.VisualFindings.Family;
import ai.verdant.vision.VisualFindings.Organ;
import ai.verdant.vision.VisualFindings.PhotoVision;

/**
 * Salidas de modelo fijas para las pruebas de integración (los modelos reales se prueban en OnnxVisionAnalyzerIT).
 * Cada prueba elige qué «ven» los modelos con {@link #next}.
 */
public class ScriptedVision implements VisionAnalyzer {

    public static final List<String> KB_IN_CLEF = List.of("Solanum tuberosum", "Malus domestica", "Rosa spp.", "Zea mays");

    public interface Script { PhotoVision photo(int slot); }

    private volatile Script next = slot -> photo(slot, "PLANTA", 0.8, List.of(), Map.of(), null, null);

    public void next(Script s) {
        this.next = s;
    }

    @Override
    public VisualFindings analyze(List<PreparedImage> images) {
        List<PhotoVision> out = new ArrayList<>();
        for (PreparedImage p : images) out.add(next.photo(p.slot()));
        return new VisualFindings(out, models(), true, KB_IN_CLEF);
    }

    @Override
    public List<String> models() {
        return List.of("prueba");
    }

    public static PhotoVision photo(int slot, String organ, double organProb, List<ClefPrediction> clef,
                                    Map<String, Double> clefKb, Family family, DiseasePrediction disease) {
        return new PhotoVision(slot, List.of(new Organ(organ, organProb), new Organ("OBJETO", 1 - organProb)), clef, clefKb,
                family, List.of(), disease, disease == null ? List.of() : List.of(disease));
    }

    public static DiseasePrediction disease(String name, double prob) {
        int i = DiseaseLabels.indexOf(name);
        if (i < 0) throw new IllegalArgumentException(name);
        return new DiseasePrediction(i, prob);
    }
}
