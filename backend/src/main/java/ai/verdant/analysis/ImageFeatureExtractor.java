package ai.verdant.analysis;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.springframework.stereotype.Component;

import ai.verdant.image.PreparedImage;

/**
 * Análisis visual local y determinista: clasifica los píxeles por tono, saturación
 * y brillo (HSV) para estimar la proporción de vegetación, de tonos amarillos y de
 * zonas marrones o blanquecinas sobre las hojas, cuenta manchas aisladas y mide la
 * nitidez y la luz. No es un modelo de reconocimiento: no reconoce especies ni
 * enfermedades (de eso se encargan los modelos de ai.verdant.vision). Sus resultados se
 * presentan como "indicios" de color, sin confirmar.
 */
@Component
public class ImageFeatureExtractor {

    static final int ANALYSIS_SIZE = 256;
    static final int SHARPNESS_SIZE = 512;

    static final double MIN_VEGETATION_PCT = 5.0;
    static final double YELLOW_INDICATOR_PCT = 20.0;
    static final double LESION_INDICATOR_PCT = 5.0;
    static final int SPOT_INDICATOR_COUNT = 6;
    static final double WHITISH_INDICATOR_PCT = 4.0;
    static final double BLUR_THRESHOLD = 25.0;

    private static final byte OTHER = 0, GREEN = 1, YELLOW = 2, BROWN = 3, DARK = 4, WHITISH = 5;

    public List<ImageFeatures> extract(List<PreparedImage> images) {
        List<ImageFeatures> out = new ArrayList<>();
        for (PreparedImage img : images) out.add(extract(img));
        return out;
    }

    public ImageFeatures extract(PreparedImage img) {
        BufferedImage full;
        try {
            full = ImageIO.read(new ByteArrayInputStream(img.jpegBytes()));
        } catch (IOException e) {
            full = null;
        }
        if (full == null) {
            return new ImageFeatures(img.slot(), img.role(), img.width(), img.height(), 0, 0, 0, 0, 0, 0, 0,
                    List.of("No se pudo analizar la imagen."), List.of(), false);
        }
        double sharpness = sharpness(scale(full, SHARPNESS_SIZE));
        BufferedImage small = scale(full, ANALYSIS_SIZE);
        int w = small.getWidth(), h = small.getHeight(), n = w * h;
        byte[] cls = new byte[n];
        double brightnessSum = 0;
        float[] hsb = new float[3];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = small.getRGB(x, y);
                Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, hsb);
                brightnessSum += hsb[2];
                cls[y * w + x] = classify(hsb[0] * 360f, hsb[1], hsb[2]);
            }
        }
        int green = 0;
        for (byte c : cls) if (c == GREEN) green++;
        // Los amarillos solo cuentan si forman parte de una zona vegetal que también tiene verde
        // (descarta tejados, paredes o macetas amarillas separadas de la planta).
        int yellow = yellowConnectedToGreen(cls, w, h, Math.max(20, n / 200));
        int veg = green + yellow;
        // Zonas "sobre la hoja": píxeles marrones, oscuros o blanquecinos con vegetación alrededor.
        int[] integral = integralOfVegetation(cls, w, h);
        boolean[] lesion = new boolean[n];
        int lesionCount = 0, whitishCount = 0;
        int r = 3;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                byte c = cls[y * w + x];
                // Las sombras (muy oscuras) no cuentan como lesiones: solo tonos marrones o blanquecinos.
                if (c != BROWN && c != WHITISH) continue;
                int x0 = Math.max(0, x - r), y0 = Math.max(0, y - r), x1 = Math.min(w - 1, x + r), y1 = Math.min(h - 1, y + r);
                int area = (x1 - x0 + 1) * (y1 - y0 + 1);
                int vegAround = sum(integral, w, x0, y0, x1, y1);
                if (vegAround < area * 0.45) continue;
                if (c == WHITISH) whitishCount++;
                else {
                    lesion[y * w + x] = true;
                    lesionCount++;
                }
            }
        }
        int spots = countSpots(lesion, w, h, Math.max(3, n / 4000), n / 50);
        double tissue = Math.max(1, veg + lesionCount + whitishCount);
        double vegetationPct = round(100.0 * veg / n);
        double yellowPct = veg == 0 ? 0 : round(100.0 * yellow / veg);
        double lesionPct = round(100.0 * lesionCount / tissue);
        double whitishPct = round(100.0 * whitishCount / tissue);
        double brightness = round(100.0 * brightnessSum / n);

        List<String> quality = new ArrayList<>();
        if (brightness < 18) quality.add("La imagen está muy oscura.");
        else if (brightness > 92) quality.add("La imagen está sobreexpuesta (demasiada luz).");
        if (sharpness < BLUR_THRESHOLD) quality.add("La imagen parece desenfocada o movida.");
        if (vegetationPct < MIN_VEGETATION_PCT) quality.add("Apenas se distinguen tonos de vegetación en la imagen.");
        boolean usable = brightness >= 18 && vegetationPct >= MIN_VEGETATION_PCT;

        List<ImageFeatures.Indicator> indicators = new ArrayList<>();
        if (usable && vegetationPct >= 8) {
            if (yellowPct >= YELLOW_INDICATOR_PCT) {
                indicators.add(new ImageFeatures.Indicator("AMARILLEO", "Tonos amarillos en el tejido vegetal",
                        "Aproximadamente el " + fmt(yellowPct) + " % de la vegetación visible tiene tonos amarillos.",
                        List.of("amarillo_general", "clorosis_jovenes", "clorosis_viejas", "mosaico",
                                "hojas_amarillas_blandas")));
            }
            if (lesionPct >= LESION_INDICATOR_PCT || spots >= SPOT_INDICATOR_COUNT) {
                indicators.add(new ImageFeatures.Indicator("ZONAS_OSCURAS", "Zonas marrones u oscuras sobre las hojas",
                        "Cerca del " + fmt(lesionPct) + " % del tejido vegetal es marrón u oscuro"
                                + (spots > 0 ? " y se cuentan unas " + spots + " manchas aisladas." : "."),
                        List.of("manchas_concentricas", "manchas_negras", "manchas_marrones",
                                "manchas_pequenas_halo", "ennegrecido_acuoso", "puntas_secas")));
            }
            if (whitishPct >= WHITISH_INDICATOR_PCT) {
                indicators.add(new ImageFeatures.Indicator("ZONAS_BLANQUECINAS", "Zonas blanquecinas sobre el tejido verde",
                        "Cerca del " + fmt(whitishPct) + " % del tejido vegetal es blanquecino.",
                        List.of("polvo_blanco", "quemadura", "algodon", "plateado", "insectos_blancos")));
            }
        }
        return new ImageFeatures(img.slot(), img.role(), img.width(), img.height(), vegetationPct, yellowPct,
                lesionPct, whitishPct, spots, brightness, round(sharpness), quality, indicators, usable);
    }

    static byte classify(float hue, float s, float v) {
        if (v < 0.12f) return DARK;
        if (s < 0.12f && v > 0.80f) return WHITISH;
        if (hue >= 60 && hue <= 185 && s >= 0.18f && v >= 0.12f) return GREEN;
        if (hue >= 40 && hue < 60 && s >= 0.35f && v >= 0.40f) return YELLOW;
        if (hue >= 8 && hue < 40 && s >= 0.30f && v <= 0.65f) return BROWN;
        return v < 0.20f ? DARK : OTHER;
    }

    /** Píxeles amarillos de componentes conexas (verde + amarillo) con al menos un 30 % de verde. */
    static int yellowConnectedToGreen(byte[] cls, int w, int h, int minComponent) {
        int n = cls.length;
        boolean[] seen = new boolean[n];
        int[] queue = new int[n];
        int total = 0;
        for (int i = 0; i < n; i++) {
            if (seen[i] || (cls[i] != GREEN && cls[i] != YELLOW)) continue;
            int head = 0, tail = 0, g = 0, y = 0;
            queue[tail++] = i;
            seen[i] = true;
            while (head < tail) {
                int p = queue[head++];
                if (cls[p] == GREEN) g++; else y++;
                int x = p % w, yy = p / w;
                int[] nb = {x > 0 ? p - 1 : -1, x < w - 1 ? p + 1 : -1, yy > 0 ? p - w : -1, yy < h - 1 ? p + w : -1};
                for (int q : nb) {
                    if (q >= 0 && !seen[q] && (cls[q] == GREEN || cls[q] == YELLOW)) {
                        seen[q] = true;
                        queue[tail++] = q;
                    }
                }
            }
            if (g + y >= minComponent && g >= 0.3 * (g + y)) total += y;
        }
        return total;
    }

    private static int[] integralOfVegetation(byte[] cls, int w, int h) {
        int[] s = new int[(w + 1) * (h + 1)];
        for (int y = 0; y < h; y++) {
            int row = 0;
            for (int x = 0; x < w; x++) {
                byte c = cls[y * w + x];
                row += (c == GREEN || c == YELLOW) ? 1 : 0;
                s[(y + 1) * (w + 1) + (x + 1)] = s[y * (w + 1) + (x + 1)] + row;
            }
        }
        return s;
    }

    private static int sum(int[] s, int w, int x0, int y0, int x1, int y1) {
        int W = w + 1;
        return s[(y1 + 1) * W + (x1 + 1)] - s[y0 * W + (x1 + 1)] - s[(y1 + 1) * W + x0] + s[y0 * W + x0];
    }

    /** Cuenta componentes conexas de tamaño razonable (descarta ruido y fondos grandes). */
    static int countSpots(boolean[] mask, int w, int h, int minSize, int maxSize) {
        boolean[] seen = new boolean[mask.length];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        int spots = 0;
        for (int i = 0; i < mask.length; i++) {
            if (!mask[i] || seen[i]) continue;
            int size = 0;
            q.add(i);
            seen[i] = true;
            while (!q.isEmpty()) {
                int p = q.poll();
                size++;
                int x = p % w, y = p / w;
                if (x > 0 && mask[p - 1] && !seen[p - 1]) { seen[p - 1] = true; q.add(p - 1); }
                if (x < w - 1 && mask[p + 1] && !seen[p + 1]) { seen[p + 1] = true; q.add(p + 1); }
                if (y > 0 && mask[p - w] && !seen[p - w]) { seen[p - w] = true; q.add(p - w); }
                if (y < h - 1 && mask[p + w] && !seen[p + w]) { seen[p + w] = true; q.add(p + w); }
            }
            if (size >= minSize && size <= maxSize) spots++;
        }
        return spots;
    }

    /** Varianza del laplaciano sobre la luminancia: medida estándar de enfoque. */
    static double sharpness(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        if (w < 3 || h < 3) return 0;
        double[] g = new double[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y);
                g[y * w + x] = 0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF);
            }
        }
        double sum = 0, sum2 = 0;
        int n = 0;
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int i = y * w + x;
                double lap = g[i - 1] + g[i + 1] + g[i - w] + g[i + w] - 4 * g[i];
                sum += lap;
                sum2 += lap * lap;
                n++;
            }
        }
        double mean = sum / n;
        return sum2 / n - mean * mean;
    }

    static BufferedImage scale(BufferedImage src, int maxDim) {
        int w = src.getWidth(), h = src.getHeight();
        double f = Math.min(1.0, (double) maxDim / Math.max(w, h));
        int nw = Math.max(1, (int) Math.round(w * f)), nh = Math.max(1, (int) Math.round(h * f));
        if (nw == w && nh == h && src.getType() == BufferedImage.TYPE_INT_RGB) return src;
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        return out;
    }

    private static double round(double d) {
        return Math.round(d * 10.0) / 10.0;
    }

    private static String fmt(double d) {
        return d == Math.floor(d) ? String.valueOf((int) d) : String.valueOf(d).replace('.', ',');
    }
}
