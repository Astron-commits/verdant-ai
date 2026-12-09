package ai.verdant.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

import javax.imageio.ImageIO;

public final class TestImages {
    private TestImages() { }

    /** Imagen verde simple (vegetación uniforme). */
    public static byte[] image(String format, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0x5F, 0x8D, 0x4E));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(0x23, 0x4D, 0x36));
        g.fillOval(w / 4, h / 4, w / 2, h / 2);
        g.dispose();
        return encode(img, format);
    }

    /**
     * Hoja sintética sobre fondo claro, con nervios, textura y, opcionalmente, una zona
     * amarilla y manchas marrones (para probar el análisis de color).
     */
    public static byte[] leaf(int w, int h, boolean yellowZone, int brownSpots) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xE8, 0xE2, 0xD4));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(0x3E, 0x7B, 0x2E));
        g.fillOval(w / 10, h / 8, w * 8 / 10, h * 6 / 8);
        if (yellowZone) {
            g.setColor(new Color(0xD8, 0xC2, 0x3A));
            g.fillOval(w / 6, h / 4, w / 3, h / 2);
        }
        g.setColor(new Color(0x2E, 0x5E, 0x22));
        g.setStroke(new java.awt.BasicStroke(Math.max(2, w / 200f)));
        g.drawLine(w / 10, h / 2, w * 9 / 10, h / 2);
        for (int i = 1; i < 6; i++) g.drawLine(w * i / 6, h / 2, w * i / 6 + w / 12, h / 4);
        Random rnd = new Random(42);
        g.setColor(new Color(0x6B, 0x45, 0x23));
        for (int i = 0; i < brownSpots; i++) {
            int r = Math.max(6, w / 45);
            int x = w / 2 + rnd.nextInt(w / 3) - r;
            int y = h / 3 + rnd.nextInt(h / 3);
            g.fillOval(x, y, r, r);
        }
        g.dispose();
        // Textura ligera para que la nitidez sea realista.
        for (int y = 0; y < h; y += 2) {
            for (int x = 0; x < w; x += 2) {
                int rgb = img.getRGB(x, y);
                int d = rnd.nextInt(17) - 8;
                int r = clamp(((rgb >> 16) & 0xFF) + d), gg = clamp(((rgb >> 8) & 0xFF) + d), b = clamp((rgb & 0xFF) + d);
                img.setRGB(x, y, (r << 16) | (gg << 8) | b);
            }
        }
        return encode(img, "jpg");
    }

    /** Imagen gris sin vegetación (por ejemplo, una pared). */
    public static byte[] gray(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0x80, 0x80, 0x84));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(0x60, 0x60, 0x66));
        g.fillRect(w / 3, h / 3, w / 3, h / 3);
        g.dispose();
        return encode(img, "jpg");
    }

    public static byte[] dark(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0x0A, 0x14, 0x0A));
        g.fillRect(0, 0, w, h);
        g.dispose();
        return encode(img, "jpg");
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static byte[] encode(BufferedImage img, String format) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            if (!ImageIO.write(img, format, bos)) throw new IllegalStateException("sin escritor para " + format);
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
