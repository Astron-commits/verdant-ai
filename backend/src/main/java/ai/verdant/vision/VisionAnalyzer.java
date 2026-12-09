package ai.verdant.vision;

import java.util.List;

import ai.verdant.image.PreparedImage;

/** Reconocimiento visual de las fotos. La implementación real usa ONNX Runtime con modelos abiertos. */
public interface VisionAnalyzer {

    /**
     * Analiza las fotos con los modelos de reconocimiento.
     *
     * @throws VisionUnavailableException si los modelos no están instalados o no se pueden cargar
     */
    VisualFindings analyze(List<PreparedImage> images);

    /** Nombres de los modelos disponibles (vacío si no están instalados). */
    List<String> models();
}
