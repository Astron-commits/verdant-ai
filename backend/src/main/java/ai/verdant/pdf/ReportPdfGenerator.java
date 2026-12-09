package ai.verdant.pdf;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import ai.verdant.service.model.AnalysisResult;
import ai.verdant.service.model.CompleteReport;
import ai.verdant.service.model.SourceRef;

/**
 * Genera el informe completo en PDF (A4, máximo dos páginas) con OpenPDF
 * (licencia LGPL 2.1 / MPL 2.0). Si el contenido no cabe, se reduce de forma
 * progresiva (tipografía y número de elementos) hasta respetar el límite.
 */
@Component
public class ReportPdfGenerator {

    public static final int MAX_PAGES = 2;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy, HH:mm",
            Locale.forLanguageTag("es")).withZone(ZoneId.systemDefault());

    public byte[] generate(CompleteReport report, byte[] photo) {
        byte[] out = null;
        for (int level = 0; level < 4; level++) {
            out = render(report, photo, new Layout(level));
            if (pages(out) <= MAX_PAGES) return out;
        }
        return out;
    }

    static int pages(byte[] pdf) {
        try (PdfReader r = new PdfReader(pdf)) {
            return r.getNumberOfPages();
        } catch (Exception e) {
            return Integer.MAX_VALUE;
        }
    }

    /** Parámetros de compactación: nivel 0 (holgado) a 3 (muy compacto). */
    private record Layout(int level) {
        float body() { return 9.2f - level * 0.6f; }
        int maxItems() { return 5 - level; }
        int maxChars() { return 520 - level * 110; }
        int maxSources() { return 10 - level * 2; }
        float photoWidth() { return 150 - level * 15; }
    }

    private byte[] render(CompleteReport r, byte[] photo, Layout L) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 42, 42, 92, 52);
        PdfWriter writer = PdfWriter.getInstance(doc, bos);
        writer.setPageEvent(new HeaderFooter(r));
        doc.addTitle("VERDANT AI — Informe de evaluación vegetal");
        doc.addCreator("VERDANT AI");
        doc.open();

        Font body = font(L.body(), Font.NORMAL, new Color(0x2B, 0x2B, 0x2B));
        Font bold = font(L.body(), Font.BOLD, new Color(0x2B, 0x2B, 0x2B));
        Font small = font(L.body() - 1.2f, Font.NORMAL, new Color(0x55, 0x55, 0x55));
        Font section = font(L.body() + 2.4f, Font.BOLD, LogoPainter.FOREST);

        if (r.demo()) {
            PdfPTable demo = new PdfPTable(1);
            demo.setWidthPercentage(100);
            PdfPCell c = new PdfPCell(new Phrase("MODO DEMOSTRACIÓN — La observación visual de este informe es un "
                    + "ejemplo fijo y no corresponde a fotografías analizadas.", font(L.body(), Font.BOLD, Color.WHITE)));
            c.setBackgroundColor(LogoPainter.EARTH);
            c.setBorder(Rectangle.NO_BORDER);
            c.setPadding(6);
            demo.addCell(c);
            demo.setSpacingAfter(6);
            doc.add(demo);
        }

        // --- Identificación + foto
        AnalysisResult.Identification id = r.identification();
        AnalysisResult.Candidate best = id.candidates().get(0);
        PdfPTable top = new PdfPTable(photo != null ? 2 : 1);
        top.setWidthPercentage(100);
        if (photo != null) top.setWidths(new float[]{L.photoWidth(), 511 - L.photoWidth()});
        if (photo != null) {
            try {
                Image img = Image.getInstance(photo);
                img.scaleToFit(L.photoWidth() - 8, 170 - L.level() * 20);
                PdfPCell pc = new PdfPCell(img, false);
                pc.setBorder(Rectangle.NO_BORDER);
                pc.setPaddingRight(8);
                pc.setVerticalAlignment(Element.ALIGN_TOP);
                top.addCell(pc);
            } catch (Exception e) {
                top.addCell(noBorder(new Phrase("Fotografía no disponible", small)));
            }
        }
        PdfPTable idt = new PdfPTable(new float[]{1.1f, 2.6f});
        idt.setWidthPercentage(100);
        Paragraph name = new Paragraph(best.scientificName(), font(L.body() + 6, Font.BOLDITALIC, LogoPainter.FOREST));
        PdfPCell nameCell = new PdfPCell(name);
        nameCell.setColspan(2);
        nameCell.setBorder(Rectangle.NO_BORDER);
        nameCell.setPaddingBottom(4);
        idt.addCell(nameCell);
        row(idt, "Nombre común", best.commonName(), bold, body);
        row(idt, "Familia / Género", best.family() + " / " + best.genus(), bold, body);
        row(idt, "Confianza", Math.round(best.confidence() * 100) + "%" + (id.ambiguous()
                ? " — identificación no definitiva" : ""), bold, body);
        if (id.candidates().size() > 1) {
            StringBuilder alt = new StringBuilder();
            for (AnalysisResult.Candidate c : id.candidates().subList(1, id.candidates().size())) {
                if (alt.length() > 0) alt.append("; ");
                alt.append(c.scientificName()).append(" (").append(Math.round(c.confidence() * 100)).append("%)");
            }
            row(idt, "Alternativas", alt.toString(), bold, body);
        }
        PdfPCell hc = new PdfPCell(new Phrase(r.health().label(), font(L.body() + 0.5f, Font.BOLD, Color.WHITE)));
        hc.setBackgroundColor(healthColor(r.health().status()));
        hc.setBorder(Rectangle.NO_BORDER);
        hc.setPadding(5);
        PdfPCell hl = noBorder(new Phrase("Estado de salud", bold));
        hl.setPaddingTop(5);
        idt.addCell(hl);
        idt.addCell(hc);
        PdfPCell idCell = new PdfPCell(idt);
        idCell.setBorder(Rectangle.NO_BORDER);
        top.addCell(idCell);
        top.setSpacingAfter(6);
        doc.add(top);

        // --- Resumen ejecutivo
        heading(doc, "Resumen ejecutivo", section);
        doc.add(para(cut(r.executiveSummary(), L.maxChars()), body));
        if (r.speciesCharacteristics() != null && !r.speciesCharacteristics().isBlank()) {
            heading(doc, "Características de la especie", section);
            doc.add(para(cut(r.speciesCharacteristics(), L.maxChars()), body));
        }

        // --- Evaluación de salud
        heading(doc, "Evaluación de salud y síntomas observados", section);
        if (r.health().rationale() != null) doc.add(para(cut(r.health().rationale(), L.maxChars()), body));
        if (r.symptoms().isEmpty()) {
            doc.add(para("No se observaron síntomas visibles en las fotografías.", body));
        } else {
            for (AnalysisResult.Symptom s : r.symptoms().stream().limit(L.maxItems()).toList()) {
                doc.add(bullet(s.description() + (s.location() != null ? " — " + s.location() : "")
                        + (s.severity() != null ? " (" + s.severity() + ")" : ""), body));
            }
        }

        // --- Diagnóstico diferencial
        heading(doc, "Diagnóstico probable y diferencial", section);
        if (r.differential().isEmpty()) {
            doc.add(para("No hay hipótesis con suficiente respaldo en la información disponible.", body));
        } else {
            PdfPTable t = new PdfPTable(new float[]{2.2f, 1.4f, 0.9f, 0.9f, 3.6f});
            t.setWidthPercentage(100);
            t.setHeaderRows(1);
            for (String h : new String[]{"Hipótesis", "Tipo", "Prob.", "Estado", "Evidencia (a favor / en contra)"}) {
                PdfPCell c = new PdfPCell(new Phrase(h, font(L.body() - 0.5f, Font.BOLD, Color.WHITE)));
                c.setBackgroundColor(LogoPainter.FOREST);
                c.setBorderColor(LogoPainter.FOREST);
                c.setPadding(4);
                t.addCell(c);
            }
            boolean alt = false;
            for (CompleteReport.Differential d : r.differential().stream().limit(L.maxItems()).toList()) {
                Color bg = alt ? LogoPainter.BEIGE : Color.WHITE;
                alt = !alt;
                String nameTxt = d.name() + (d.causalAgent() != null ? "\n" + d.causalAgent() : "");
                cell(t, nameTxt, bold, bg);
                cell(t, shortType(d.type()), small, bg);
                cell(t, d.likelihood(), body, bg);
                cell(t, d.status().equals("PROBABLE") ? "Probable" : "Hipótesis", body, bg);
                String ev = "+ " + cut(d.evidenceFor(), L.maxChars() / 3)
                        + (d.evidenceAgainst() != null && !d.evidenceAgainst().isBlank()
                        ? "\n− " + cut(d.evidenceAgainst(), L.maxChars() / 4) : "")
                        + (d.citations().isEmpty() ? "" : "\n" + String.join(" ", d.citations().stream()
                        .map(c -> c.substring(0, c.indexOf(']') + 1)).toList()));
                cell(t, ev, small, bg);
            }
            t.setSpacingAfter(3);
            doc.add(t);
            if (r.differentialNotes() != null && !r.differentialNotes().isBlank()) {
                doc.add(para("Cómo distinguirlas: " + cut(r.differentialNotes(), L.maxChars()), small));
            }
        }

        // --- Recomendaciones
        heading(doc, "Recomendaciones", section);
        if (r.mainRecommendation() != null) {
            doc.add(para("Recomendación principal: " + cut(r.mainRecommendation(), L.maxChars()), bold));
        }
        PdfPTable rec = new PdfPTable(2);
        rec.setWidthPercentage(100);
        rec.addCell(listCell("Tratamiento y manejo", r.treatments(), L, bold, body));
        rec.addCell(listCell("Medidas preventivas", r.prevention(), L, bold, body));
        rec.setSpacingAfter(2);
        doc.add(rec);
        if (r.additionalInfoNeeded() != null && !r.additionalInfoNeeded().isEmpty()) {
            doc.add(para("Para confirmar: " + String.join(" · ", r.additionalInfoNeeded().stream()
                    .limit(Math.max(2, L.maxItems() - 1)).toList()), small));
        }

        // --- Fuentes
        heading(doc, "Fuentes consultadas", section);
        int n = 1;
        for (SourceRef s : r.bibliography().stream().limit(L.maxSources()).toList()) {
            Paragraph p = new Paragraph();
            p.setLeading(L.body() + 1.5f);
            p.add(new Chunk(n++ + ". " + s.name() + (s.kind().equals("API") ? " [consulta en tiempo real]" : "")
                    + " ", small));
            if (s.url() != null) {
                Chunk link = new Chunk(cut(s.url(), 95), font(L.body() - 1.6f, Font.UNDERLINE, LogoPainter.LEAF));
                link.setAnchor(s.url());
                p.add(link);
            }
            doc.add(p);
        }
        if (r.bibliography().size() > L.maxSources()) {
            doc.add(para("(+" + (r.bibliography().size() - L.maxSources()) + " referencias más en la plataforma)", small));
        }
        doc.add(para("Proveedor de razonamiento: " + r.reasoningProvider() + ". Este informe es orientativo y no "
                + "sustituye el examen presencial o de laboratorio de un profesional en sanidad vegetal.", small));
        doc.close();
        return bos.toByteArray();
    }

    // ---------------------------------------------------------------- helpers

    private static Font font(float size, int style, Color color) {
        return new Font(Font.HELVETICA, size, style, color);
    }

    private static void heading(Document doc, String text, Font f) {
        Paragraph p = new Paragraph(text, f);
        p.setSpacingBefore(7);
        p.setSpacingAfter(2);
        doc.add(p);
    }

    private static Paragraph para(String text, Font f) {
        Paragraph p = new Paragraph(text == null ? "—" : text, f);
        p.setLeading(f.getSize() * 1.32f);
        p.setSpacingAfter(2);
        return p;
    }

    private static Paragraph bullet(String text, Font f) {
        Paragraph p = new Paragraph("•  " + text, f);
        p.setIndentationLeft(8);
        p.setLeading(f.getSize() * 1.3f);
        return p;
    }

    private static void row(PdfPTable t, String label, String value, Font lf, Font vf) {
        t.addCell(noBorder(new Phrase(label, lf)));
        t.addCell(noBorder(new Phrase(value == null ? "—" : value, vf)));
    }

    private static PdfPCell noBorder(Phrase p) {
        PdfPCell c = new PdfPCell(p);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPaddingBottom(3);
        return c;
    }

    private static void cell(PdfPTable t, String text, Font f, Color bg) {
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "—" : text, f));
        c.setBackgroundColor(bg);
        c.setBorderColor(LogoPainter.LIGHT);
        c.setPadding(4);
        t.addCell(c);
    }

    private static PdfPCell listCell(String title, List<String> items, Layout L, Font tf, Font bf) {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setPaddingRight(8);
        c.addElement(new Paragraph(title, tf));
        if (items == null || items.isEmpty()) {
            c.addElement(para("Sin elementos específicos.", bf));
        } else {
            for (String s : items.stream().limit(L.maxItems()).toList()) c.addElement(bullet(cut(s, L.maxChars() / 2), bf));
        }
        return c;
    }

    private static String shortType(String type) {
        try {
            return ai.verdant.domain.ProblemType.valueOf(type).shortLabel();
        } catch (RuntimeException e) {
            return type;
        }
    }

    private static Color healthColor(String status) {
        return switch (status) {
            case "BUENA" -> LogoPainter.LEAF;
            case "ESTRES" -> new Color(0xB8, 0x8A, 0x2E);
            case "ATENCION" -> new Color(0xA2, 0x4B, 0x32);
            default -> new Color(0x7A, 0x7A, 0x7A);
        };
    }

    static String cut(String s, int max) {
        if (s == null) return "—";
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, Math.max(0, max - 1)).trim() + "…";
    }

    /** Cabecera con logotipo, título y fecha; pie con lema y número de página. */
    private static final class HeaderFooter extends PdfPageEventHelper {
        private final CompleteReport r;

        HeaderFooter(CompleteReport r) {
            this.r = r;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            Rectangle page = document.getPageSize();
            float top = page.getTop();
            cb.saveState();
            cb.setColorFill(LogoPainter.BEIGE);
            cb.rectangle(0, top - 72, page.getWidth(), 72);
            cb.fill();
            cb.setColorFill(LogoPainter.LEAF);
            cb.rectangle(0, top - 74, page.getWidth(), 2);
            cb.fill();
            cb.restoreState();
            LogoPainter.paint(cb, 40, top - 62, 44);
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    new Phrase("VERDANT AI", font(17, Font.BOLD, LogoPainter.FOREST)), 92, top - 36, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    new Phrase("Informe técnico de evaluación vegetal", font(9.5f, Font.NORMAL, LogoPainter.EARTH)),
                    92, top - 52, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase("Fecha del análisis: " + DATE.format(r.generatedAt()), font(8.5f, Font.NORMAL,
                            new Color(0x44, 0x44, 0x44))), page.getRight() - 42, top - 36, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase("Ref. " + r.analysisId().substring(0, 8).toUpperCase(), font(8.5f, Font.NORMAL,
                            new Color(0x44, 0x44, 0x44))), page.getRight() - 42, top - 50, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    new Phrase("«El conocimiento es libre. La naturaleza nos une.»", font(8, Font.ITALIC, LogoPainter.LEAF)),
                    42, 28, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase("Página " + writer.getPageNumber(), font(8, Font.NORMAL, new Color(0x66, 0x66, 0x66))),
                    page.getRight() - 42, 28, 0);
        }
    }
}
