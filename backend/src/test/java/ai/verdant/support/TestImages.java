package ai.verdant.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

public final class TestImages {
    private TestImages() { }

    public static byte[] image(String format, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0x5F, 0x8D, 0x4E));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(0x23, 0x4D, 0x36));
        g.fillOval(w / 4, h / 4, w / 2, h / 2);
        g.dispose();
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            if (!ImageIO.write(img, format, bos)) throw new IllegalStateException("sin escritor para " + format);
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
