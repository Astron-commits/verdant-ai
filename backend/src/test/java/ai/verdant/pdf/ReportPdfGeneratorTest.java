package ai.verdant.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import ai.verdant.search.SourceStatus;
import ai.verdant.service.model.AnalysisResult;
import ai.verdant.service.model.CompleteReport;
import ai.verdant.service.model.SourceRef;
import ai.verdant.support.TestImages;

class ReportPdfGeneratorTest {

    private static String longText(int words) {
        return "palabra ".repeat(words).trim() + ".";
    }

    @Test
    void contenidoExtensoSeCompactaHastaDosPaginas() {
        List<CompleteReport.Differential> diff = new ArrayList<>();
        List<SourceRef> bib = new ArrayList<>();
        List<AnalysisResult.Symptom> symptoms = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            diff.add(new CompleteReport.Differential("Hipótesis " + i, "HONGO", "Hongo", "Agente " + i, "MEDIA",
                    "HIPOTESIS", longText(120), longText(80), List.of("[S1] Fuente", "[S2] Otra")));
            symptoms.add(new AnalysisResult.Symptom(longText(40), "Hojas", "HONGO", "Hongo", "moderada", "REPORTADO"));
        }
        for (int i = 0; i < 20; i++) bib.add(new SourceRef("Fuente " + i, "https://example.org/" + i, "API", null));
        AnalysisResult.Identification id = new AnalysisResult.Identification("INCIERTA", "Identificación incierta",
                "x", true, "x", List.of(
                new AnalysisResult.Candidate("Tomate", "Solanum lycopersicum", "Solanaceae", "Solanum", 0.6,
                        List.of(), List.of(), true, 1L, false, "Pl@ntNet"),
                new AnalysisResult.Candidate("Papa", "Solanum tuberosum", "Solanaceae", "Solanum", 0.3, List.of(),
                        List.of(), true, 2L, false, "MobileCLIP")), null, null);
        CompleteReport r = new CompleteReport("12345678-aaaa-bbbb-cccc-1234567890ab", Instant.now(), id,
                longText(200), new AnalysisResult.Health("ATENCION", "Síntomas que requieren atención", longText(150), 0.6),
                symptoms, longText(250), diff, longText(150), longText(100), List.of(longText(60), longText(60),
                longText(60), longText(60), longText(60), longText(60)), List.of(longText(60), longText(60),
                longText(60), longText(60), longText(60)), List.of(longText(30), longText(30)), bib,
                List.<SourceStatus>of(), List.of(), "Prueba");
        byte[] pdf = new ReportPdfGenerator().generate(r, TestImages.image("jpg", 900, 600));
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        assertThat(ReportPdfGenerator.pages(pdf)).isLessThanOrEqualTo(2);
    }

    @Test
    void informeSinEspecieIdentificada() {
        AnalysisResult.Identification id = new AnalysisResult.Identification("INSUFICIENTE",
                "Información insuficiente para identificar", "x", true, "Especie no identificada", List.of(), null, null);
        CompleteReport r = new CompleteReport("12345678-aaaa-bbbb-cccc-1234567890ab", Instant.now(), id, null,
                new AnalysisResult.Health("INDETERMINADO", "Estado indeterminado", "Sin datos", null), List.of(),
                "Resumen", List.of(), null, "Completa la observación", List.of(), List.of(), List.of(), List.of(),
                List.<SourceStatus>of(), List.of(), "Prueba");
        byte[] pdf = new ReportPdfGenerator().generate(r, null);
        assertThat(ReportPdfGenerator.pages(pdf)).isEqualTo(1);
    }
}
