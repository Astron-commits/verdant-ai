package ai.verdant.vision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import ai.verdant.config.VerdantProperties;
import ai.verdant.image.PreparedImage;

/**
 * Ejecuta los modelos reales (ONNX Runtime) sobre una foto de margaritas de la propia web.
 * Se omite si los modelos no están instalados (scripts/download-models.sh).
 */
class OnnxVisionAnalyzerIT {

    static final Path MODELS = Path.of("models");
    static final Path DAISIES = Path.of("../frontend/src/assets/margaritas-800.jpg");

    @Test
    void reconoceUnaFlorDeLaFamiliaAsteraceae() throws Exception {
        assumeTrue(Files.exists(MODELS.resolve(OnnxVisionAnalyzer.CLEF_FILE)) && Files.exists(DAISIES), "modelos no instalados");
        VerdantProperties props = new VerdantProperties(null, null, null, null, null, new VerdantProperties.Vision("models"));
        try (OnnxVisionAnalyzer analyzer = new OnnxVisionAnalyzer(props)) {
            byte[] jpeg = Files.readAllBytes(DAISIES);
            VisualFindings f = analyzer.analyze(List.of(new PreparedImage(1, "Fotografía general", jpeg, 800, 600)));
            VisualFindings.PhotoVision p = f.photos().get(0);
            assertThat(p.organs().get(0).code()).isIn("FLOR", "PLANTA", "JARDIN");
            assertThat(p.topFamily().family()).isEqualTo("Asteraceae");
            assertThat(p.clef().get(0).genus()).isIn("Leucanthemum", "Bellis", "Argyranthemum", "Anthemis", "Tripleurospermum");
            assertThat(f.kbInClef()).contains("Solanum tuberosum", "Rosa spp.");
            assertThat(f.models()).hasSizeGreaterThanOrEqualTo(2);
        }
    }

    @Test
    void preprocesadoMantieneElTamanoPedido() {
        var img = new java.awt.image.BufferedImage(1000, 700, java.awt.image.BufferedImage.TYPE_INT_RGB);
        assertThat(OnnxVisionAnalyzer.resize(img, 512, 512).getWidth()).isEqualTo(512);
        var c = OnnxVisionAnalyzer.centerCrop(img, 256, 224);
        assertThat(c.getWidth()).isEqualTo(224);
        assertThat(c.getHeight()).isEqualTo(224);
        assertThat(OnnxVisionAnalyzer.binomial("Fragaria × ananassa (Duchesne ex Weston) Duchesne ex Rozier"))
                .isEqualTo("Fragaria × ananassa");
    }
}
