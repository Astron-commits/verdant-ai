package ai.verdant.pdf;

import java.awt.Color;

import org.openpdf.text.pdf.PdfContentByte;

/**
 * Dibuja en vectorial el logotipo de VERDANT AI (hoja + lupa + nodos de conocimiento),
 * equivalente al SVG del frontend (viewBox 64x64).
 */
final class LogoPainter {

    static final Color FOREST = new Color(0x23, 0x4D, 0x36);
    static final Color LEAF = new Color(0x5F, 0x8D, 0x4E);
    static final Color LIGHT = new Color(0xDC, 0xE8, 0xD5);
    static final Color EARTH = new Color(0x8B, 0x6F, 0x47);
    static final Color BEIGE = new Color(0xF5, 0xF1, 0xE8);
    static final Color WHITE = new Color(0xFF, 0xFD, 0xF8);

    private LogoPainter() { }

    /** @param x,y esquina inferior izquierda; size lado del cuadrado en puntos. */
    static void paint(PdfContentByte cb, float x, float y, float size) {
        float s = size / 64f;
        // Coordenadas SVG (origen arriba) -> PDF (origen abajo)
        java.util.function.BiFunction<Float, Float, float[]> p = (sx, sy) -> new float[]{x + sx * s, y + (64 - sy) * s};
        cb.saveState();
        // Hoja
        cb.setColorFill(LEAF);
        float[] a = p.apply(10f, 54f), c1 = p.apply(10f, 28f), c2 = p.apply(26f, 10f), b = p.apply(54f, 10f);
        float[] c3 = p.apply(54f, 38f), c4 = p.apply(38f, 54f);
        cb.moveTo(a[0], a[1]);
        cb.curveTo(c1[0], c1[1], c2[0], c2[1], b[0], b[1]);
        cb.curveTo(c3[0], c3[1], c4[0], c4[1], a[0], a[1]);
        cb.fill();
        // Nervio / mango de la lupa
        cb.setColorStroke(FOREST);
        cb.setLineCap(PdfContentByte.LINE_CAP_ROUND);
        cb.setLineWidth(4f * s);
        float[] h1 = p.apply(12f, 52f), h2 = p.apply(29.5f, 34.5f);
        cb.moveTo(h1[0], h1[1]);
        cb.lineTo(h2[0], h2[1]);
        cb.stroke();
        // Lente
        float[] lc = p.apply(36f, 28f);
        cb.setColorFill(WHITE);
        cb.setLineWidth(3.5f * s);
        cb.circle(lc[0], lc[1], 9f * s);
        cb.fillStroke();
        // Nodos de conocimiento
        cb.setLineWidth(1.2f * s);
        float[] n1 = p.apply(32.5f, 26f), n2 = p.apply(39.5f, 25f), n3 = p.apply(36f, 32f);
        cb.moveTo(n1[0], n1[1]); cb.lineTo(n2[0], n2[1]); cb.lineTo(n3[0], n3[1]); cb.lineTo(n1[0], n1[1]);
        cb.stroke();
        cb.setColorFill(LEAF);
        for (float[] n : new float[][]{n1, n2, n3}) {
            cb.circle(n[0], n[1], 1.9f * s);
            cb.fill();
        }
        cb.restoreState();
    }
}
