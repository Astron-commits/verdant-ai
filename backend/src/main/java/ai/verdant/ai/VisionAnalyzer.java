package ai.verdant.ai;

import java.util.List;

import ai.verdant.ai.model.VisualAnalysis;
import ai.verdant.image.PreparedImage;

/** Proveedor de análisis visual. Implementación actual: Gemini. */
public interface VisionAnalyzer {
    String name();
    String model();
    boolean isConfigured();
    VisualAnalysis analyze(List<PreparedImage> images);
}
