package ai.verdant.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import ai.verdant.config.VerdantProperties;
import ai.verdant.support.TestImages;

class ImageServiceTest {

    private final ImageService service = new ImageService(new VerdantProperties(null, null,
            new VerdantProperties.Upload(1, 800, 30), null, null, null));

    private static MultipartFile file(String name, byte[] data) {
        return new MockMultipartFile("images", name, "image/jpeg", data);
    }

    @Test
    void aceptaJpgPngYRedimensionaSinExif() throws Exception {
        List<PreparedImage> out = service.prepare(List.of(
                file("a.jpg", TestImages.image("jpg", 2000, 1000)),
                file("b.png", TestImages.image("png", 600, 600))), List.of(3, 1));
        assertThat(out).hasSize(2);
        assertThat(out.get(0).slot()).isEqualTo(1);
        assertThat(out.get(1).slot()).isEqualTo(3);
        assertThat(out.get(1).width()).isEqualTo(800);
        assertThat(out.get(1).height()).isEqualTo(400);
        assertThat(ImageIO.read(new ByteArrayInputStream(out.get(1).jpegBytes()))).isNotNull();
        assertThat(ImageService.detectFormat(out.get(0).jpegBytes())).isEqualTo("jpeg");
    }

    @Test
    void detectaWebpPorFirma() {
        byte[] webpHeader = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P'};
        assertThat(ImageService.detectFormat(webpHeader)).isEqualTo("webp");
    }

    @Test
    void rechazaArchivoQueNoEsImagenAunqueTengaExtensionJpg() {
        assertThatThrownBy(() -> service.prepare(List.of(file("x.jpg", "<script>alert(1)</script>".getBytes())), null))
                .isInstanceOf(ImageValidationException.class)
                .hasMessageContaining("formato no admitido");
    }

    @Test
    void rechazaImagenDemasiadoPequena() {
        assertThatThrownBy(() -> service.prepare(List.of(file("x.png", TestImages.image("png", 100, 100))), null))
                .isInstanceOf(ImageValidationException.class)
                .hasMessageContaining("demasiado pequeña");
    }

    @Test
    void rechazaMasDeTresImagenesYArchivosGrandes() {
        byte[] ok = TestImages.image("png", 300, 300);
        assertThatThrownBy(() -> service.prepare(List.of(file("1", ok), file("2", ok), file("3", ok), file("4", ok)), null))
                .hasMessageContaining("como máximo tres");
        byte[] big = new byte[2 * 1024 * 1024];
        System.arraycopy(ok, 0, big, 0, ok.length);
        assertThatThrownBy(() -> service.prepare(List.of(file("big.png", big)), null))
                .hasMessageContaining("supera el tamaño máximo");
    }

    @Test
    void huellaEsDeterministaParaLasMismasImagenes() {
        byte[] img = TestImages.image("png", 300, 300);
        String a = ImageService.fingerprint(service.prepare(List.of(file("a.png", img)), null));
        String b = ImageService.fingerprint(service.prepare(List.of(file("a.png", img)), null));
        assertThat(a).isEqualTo(b).hasSize(64);
    }
}
