package ai.verdant.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import ai.verdant.image.PreparedImage;
import ai.verdant.support.TestImages;

class ImageFeatureExtractorTest {

    private final ImageFeatureExtractor extractor = new ImageFeatureExtractor();

    private ImageFeatures run(byte[] jpeg, int slot) throws Exception {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpeg));
        return extractor.extract(new PreparedImage(slot, "Prueba", jpeg, img.getWidth(), img.getHeight()));
    }

    @Test
    void hojaSanaSinIndicios() throws Exception {
        ImageFeatures f = run(TestImages.leaf(800, 600, false, 0), 1);
        assertThat(f.usable()).isTrue();
        assertThat(f.vegetationPct()).isGreaterThan(30);
        assertThat(f.indicators()).isEmpty();
        assertThat(f.qualityIssues()).isEmpty();
    }

    @Test
    void manchasMarronesGeneranIndicioDeZonasOscuras() throws Exception {
        ImageFeatures f = run(TestImages.leaf(800, 600, false, 25), 3);
        assertThat(f.spotCount()).isGreaterThanOrEqualTo(6);
        assertThat(f.indicators()).extracting(ImageFeatures.Indicator::code).contains("ZONAS_OSCURAS");
        assertThat(f.indicators()).extracting(ImageFeatures.Indicator::code).doesNotContain("AMARILLEO");
    }

    @Test
    void zonaAmarillaGeneraIndicioDeAmarilleo() throws Exception {
        ImageFeatures f = run(TestImages.leaf(800, 600, true, 0), 2);
        assertThat(f.yellowPct()).isGreaterThan(18);
        assertThat(f.indicators()).extracting(ImageFeatures.Indicator::code).contains("AMARILLEO");
    }

    @Test
    void imagenSinVegetacionNoEsUtilizable() throws Exception {
        ImageFeatures f = run(TestImages.gray(600, 600), 1);
        assertThat(f.usable()).isFalse();
        assertThat(f.qualityIssues()).anyMatch(q -> q.contains("vegetación"));
    }

    @Test
    void imagenOscuraSeInforma() throws Exception {
        ImageFeatures f = run(TestImages.dark(600, 600), 1);
        assertThat(f.usable()).isFalse();
        assertThat(f.qualityIssues()).anyMatch(q -> q.contains("oscura"));
    }

    @Test
    void imagenLisaSeConsideraDesenfocada() throws Exception {
        ImageFeatures f = run(TestImages.image("jpg", 600, 600), 1);
        assertThat(f.qualityIssues()).anyMatch(q -> q.contains("desenfocada"));
    }
}
