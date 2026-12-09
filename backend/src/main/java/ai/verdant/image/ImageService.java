package ai.verdant.image;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import ai.verdant.config.VerdantProperties;

/**
 * Valida (formato real por firma de bytes, tamaño, dimensiones) y normaliza las
 * fotografías antes de enviarlas a la IA. Las imágenes solo viven en memoria.
 */
@Service
public class ImageService {

    public static final String[] ROLES = {
            "Vista general de la planta",
            "Vista cercana de hojas o flores",
            "Zona con síntomas o anomalías"};

    private static final int MIN_DIMENSION = 200;
    private static final long MAX_PIXELS = 50_000_000L;

    private final VerdantProperties props;

    public ImageService(VerdantProperties props) {
        this.props = props;
    }

    public List<PreparedImage> prepare(List<MultipartFile> files, List<Integer> slots) {
        List<String> problems = new ArrayList<>();
        List<PreparedImage> result = new ArrayList<>();
        if (files == null || files.isEmpty()) {
            throw new ImageValidationException(List.of("Debes subir al menos una fotografía de la planta."));
        }
        if (files.size() > 3) {
            throw new ImageValidationException(List.of("Puedes subir como máximo tres fotografías."));
        }
        long maxBytes = props.upload().maxFileMb() * 1024L * 1024L;
        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            int slot = (slots != null && i < slots.size() && slots.get(i) != null) ? slots.get(i) : i + 1;
            if (slot < 1 || slot > 3) slot = i + 1;
            String label = "Fotografía " + slot + " (" + ROLES[slot - 1].toLowerCase() + ")";
            try {
                if (file.isEmpty()) {
                    problems.add(label + ": el archivo está vacío.");
                    continue;
                }
                if (file.getSize() > maxBytes) {
                    problems.add(label + ": supera el tamaño máximo de " + props.upload().maxFileMb() + " MB.");
                    continue;
                }
                byte[] bytes = file.getBytes();
                String format = detectFormat(bytes);
                if (format == null) {
                    problems.add(label + ": formato no admitido. Usa JPG, JPEG, PNG o WEBP.");
                    continue;
                }
                BufferedImage image = decode(bytes);
                if (image == null) {
                    problems.add(label + ": no se pudo leer la imagen; puede estar dañada.");
                    continue;
                }
                if ((long) image.getWidth() * image.getHeight() > MAX_PIXELS) {
                    problems.add(label + ": la resolución es demasiado grande.");
                    continue;
                }
                if (image.getWidth() < MIN_DIMENSION || image.getHeight() < MIN_DIMENSION) {
                    problems.add(label + ": la imagen es demasiado pequeña (mínimo " + MIN_DIMENSION
                            + " px por lado) para distinguir detalles botánicos.");
                    continue;
                }
                BufferedImage resized = resize(image, props.upload().maxDimension());
                result.add(new PreparedImage(slot, ROLES[slot - 1], toJpeg(resized), resized.getWidth(),
                        resized.getHeight()));
            } catch (IOException | RuntimeException e) {
                problems.add(label + ": no se pudo procesar la imagen.");
            }
        }
        if (!problems.isEmpty()) throw new ImageValidationException(problems);
        result.sort((a, b) -> Integer.compare(a.slot(), b.slot()));
        return result;
    }

    /** Identifica el formato por la firma de bytes, no por la extensión ni el Content-Type. */
    static String detectFormat(byte[] b) {
        if (b.length < 12) return null;
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "jpeg";
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "png";
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "webp";
        return null;
    }

    private BufferedImage decode(byte[] bytes) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }

    private BufferedImage resize(BufferedImage src, int maxDim) {
        int w = src.getWidth();
        int h = src.getHeight();
        double scale = Math.min(1.0, (double) maxDim / Math.max(w, h));
        int nw = Math.max(1, (int) Math.round(w * scale));
        int nh = Math.max(1, (int) Math.round(h * scale));
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, nw, nh);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        return out;
    }

    private byte[] toJpeg(BufferedImage img) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(bos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.85f);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
        return bos.toByteArray();
    }

    public static String fingerprint(List<PreparedImage> images) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (PreparedImage img : images) {
                md.update((byte) img.slot());
                md.update(img.jpegBytes());
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
