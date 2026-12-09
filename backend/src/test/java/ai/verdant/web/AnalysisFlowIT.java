package ai.verdant.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import ai.verdant.support.FakeSourcesServer;
import ai.verdant.support.ScriptedVision;
import ai.verdant.support.TestImages;
import ai.verdant.vision.VisualFindings.ClefPrediction;
import ai.verdant.vision.VisualFindings.Family;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Flujo completo PLANTEAR -> informe rápido -> informe completo -> PDF con el análisis automático.
 * El usuario solo envía fotos. Los modelos de reconocimiento se sustituyen por salidas fijas (ScriptedVision)
 * para probar la fusión, los filtros y los informes; GBIF y POWO se simulan con un servidor local.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AnalysisFlowIT {

    static FakeSourcesServer fake;

    static {
        try {
            fake = new FakeSourcesServer();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        TestDb.sqlite(r, "flow");
        r.add("verdant.search.gbif-base-url", () -> fake.baseUrl() + "/gbif");
        r.add("verdant.search.powo-base-url", () -> fake.baseUrl() + "/powo");
        r.add("verdant.security.analyses-per-day-per-ip", () -> "100");
        r.add("verdant.security.analysis-requests-per-minute", () -> "100");
    }

    @AfterAll
    static void stop() {
        fake.close();
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Autowired ScriptedVision vision;

    @TestConfiguration
    static class Models {
        @Bean
        @Primary
        ScriptedVision scriptedVision() {
            return new ScriptedVision();
        }
    }

    private MockMultipartFile file(String name, byte[] bytes) {
        return new MockMultipartFile("images", name, "image/jpeg", bytes);
    }

    /** Hoja de papa con tizón temprano según el modelo de hojas; Pl@ntNet reconoce la papa. */
    private void potatoWithEarlyBlight() {
        vision.next(slot -> slot == 1
                ? ScriptedVision.photo(1, "PLANTA", 0.8, List.of(new ClefPrediction("Solanum tuberosum L.", "Solanum", "Solanaceae", 0.6)),
                        Map.of("Solanum tuberosum", 0.6), new Family("Solanaceae", 0.85), null)
                : ScriptedVision.photo(slot, "HOJA", 0.85, List.of(), Map.of("Solanum tuberosum", 0.3), new Family("Solanaceae", 0.7),
                        ScriptedVision.disease("Tizón temprano de la papa", 0.95)));
    }

    @Test
    void flujoCompletoAutomaticoSinPreguntas() throws Exception {
        potatoWithEarlyBlight();
        MvcResult res = mvc.perform(multipart("/api/analyses")
                        .file(file("general.jpg", TestImages.leaf(900, 700, false, 0)))
                        .file(file("hojas.jpg", TestImages.leaf(900, 700, false, 25)))
                        .param("slots", "1").param("slots", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.identification.status").value("PROBABLE"))
                .andExpect(jsonPath("$.identification.candidates[0].scientificName").value("Solanum tuberosum"))
                .andExpect(jsonPath("$.identification.candidates[0].source").value(org.hamcrest.Matchers.containsString("Pl@ntNet")))
                .andExpect(jsonPath("$.identification.candidates[0].declared").value(false))
                .andExpect(jsonPath("$.causes[0].name").value(org.hamcrest.Matchers.startsWith("Tizón temprano")))
                .andExpect(jsonPath("$.causes[0].status").value("SOSPECHADA"))
                .andExpect(jsonPath("$.health.status").value("ATENCION"))
                .andExpect(jsonPath("$.symptoms[0].origin").value("DETECTADO_MODELO"))
                .andExpect(jsonPath("$.imageAnalysis.length()").value(2))
                .andExpect(jsonPath("$.additionalInfoNeeded.length()").value(0))
                .andExpect(jsonPath("$.sources[?(@.kind=='MODELO')]").exists())
                .andExpect(jsonPath("$.method.enfermedades").exists())
                .andReturn();
        String body = res.getResponse().getContentAsString();
        assertThat(body).doesNotContain("CONFIRMADA").doesNotContain("REPORTADO").doesNotContainIgnoringCase("gemini")
                .doesNotContainIgnoringCase("deepseek");
        JsonNode result = mapper.readTree(body);
        String id = result.path("analysisId").asString();
        // Las recomendaciones proceden de las fichas de la base local.
        assertThat(result.path("mainRecommendation").asString()).contains("tizón temprano");
        assertThat(result.path("recommendations").size()).isGreaterThan(0);
        assertThat(result.path("sources").toString()).contains("BASE_LOCAL");

        MvcResult quick = mvc.perform(post("/api/analyses/" + id + "/quick-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identificationStatus").value("PROBABLE"))
                .andExpect(jsonPath("$.causes[0].name").value(org.hamcrest.Matchers.startsWith("Tizón temprano")))
                .andReturn();
        assertThat(quick.getResponse().getContentAsString()).contains("Análisis automático de las fotos");

        MvcResult complete = mvc.perform(post("/api/analyses/" + id + "/complete-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.externalSources[?(@.sourceCode=='GBIF')].ok").value(true))
                .andExpect(jsonPath("$.differential[0].status").value("SOSPECHADA"))
                .andReturn();
        JsonNode c = mapper.readTree(complete.getResponse().getContentAsString());
        assertThat(c.path("treatments").size()).isGreaterThan(0);
        assertThat(c.path("bibliography").toString()).contains("\"kind\":\"API\"").contains("\"kind\":\"MODELO\"");

        MvcResult pdf = mvc.perform(get("/api/analyses/" + id + "/report.pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")))
                .andReturn();
        try (PdfReader reader = new PdfReader(pdf.getResponse().getContentAsByteArray())) {
            assertThat(reader.getNumberOfPages()).isBetween(1, 2);
        }
        mvc.perform(get("/api/analyses/" + id + "/report.pdf").param("download", "true"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")));
    }

    @Test
    void elParametroObservacionYaNoExisteYSeIgnora() throws Exception {
        potatoWithEarlyBlight();
        mvc.perform(multipart("/api/analyses").file(file("hoja.jpg", TestImages.leaf(800, 600, false, 0)))
                        .param("observation", "{\"symptoms\": [\"manchas_concentricas\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identification.candidates[0].scientificName").value("Solanum tuberosum"));
    }

    @Test
    void modelosDudososNoInventanEspecieNiDiagnostico() throws Exception {
        vision.next(slot -> ScriptedVision.photo(slot, "HOJA", 0.7,
                List.of(new ClefPrediction("Valeriana tripteris L.", "Valeriana", "Caprifoliaceae", 0.1)), Map.of(),
                new Family("Caprifoliaceae", 0.25), ScriptedVision.disease("Tizón norteño de la hoja del maíz", 0.7)));
        MvcResult res = mvc.perform(multipart("/api/analyses").file(file("hoja.jpg", TestImages.leaf(800, 600, false, 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.identification.status").value("INSUFICIENTE"))
                .andExpect(jsonPath("$.identification.candidates.length()").value(0))
                .andExpect(jsonPath("$.causes.length()").value(0))
                .andExpect(jsonPath("$.health.status").value("INDETERMINADO"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("Las fotografías no permiten identificar")))
                .andReturn();
        String id = mapper.readTree(res.getResponse().getContentAsString()).path("analysisId").asString();
        // Los informes funcionan aunque no haya especie identificada.
        mvc.perform(post("/api/analyses/" + id + "/quick-report")).andExpect(status().isOk())
                .andExpect(jsonPath("$.identification").value(org.hamcrest.Matchers.containsString("no identificada")));
        mvc.perform(post("/api/analyses/" + id + "/complete-report")).andExpect(status().isOk());
        mvc.perform(get("/api/analyses/" + id + "/report.pdf")).andExpect(status().isOk());
    }

    @Test
    void especieFueraDeLaBaseSeNombraSinFicha() throws Exception {
        vision.next(slot -> ScriptedVision.photo(slot, "FLOR", 0.9,
                List.of(new ClefPrediction("Bellis perennis L.", "Bellis", "Asteraceae", 0.9)), Map.of(),
                new Family("Asteraceae", 0.95), null));
        mvc.perform(multipart("/api/analyses").file(file("flor.jpg", TestImages.leaf(800, 600, false, 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identification.status").value("PROBABLE"))
                .andExpect(jsonPath("$.identification.candidates[0].scientificName").value("Bellis perennis"))
                .andExpect(jsonPath("$.identification.candidates[0].inKnowledgeBase").value(false))
                .andExpect(jsonPath("$.health.status").value("BUENA"))
                .andExpect(jsonPath("$.causes.length()").value(0));
    }

    @Test
    void enfermedadIncoherenteConLaFamiliaSeDescarta() throws Exception {
        vision.next(slot -> ScriptedVision.photo(slot, "HOJA", 0.9,
                List.of(new ClefPrediction("Rosa chinensis Jacq.", "Rosa", "Rosaceae", 0.7)), Map.of("Rosa spp.", 0.7),
                new Family("Rosaceae", 0.8), ScriptedVision.disease("Tizón tardío del tomate", 0.97)));
        mvc.perform(multipart("/api/analyses").file(file("rosa.jpg", TestImages.leaf(800, 600, false, 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identification.candidates[0].scientificName").value("Rosa spp."))
                .andExpect(jsonPath("$.causes[?(@.name =~ /Tizón.*/)]").isEmpty())
                .andExpect(jsonPath("$.notices[?(@ =~ /.*descartados.*/)]").exists());
    }

    @Test
    void fotoSinPlantaPideNuevasFotos() throws Exception {
        vision.next(slot -> ScriptedVision.photo(slot, "PERSONA", 0.9, List.of(), Map.of(), null, null));
        mvc.perform(multipart("/api/analyses").file(file("persona.jpg", TestImages.leaf(600, 600, false, 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_MORE_PHOTOS"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("Las fotografías no permiten identificar")))
                .andExpect(jsonPath("$.requestedPhotos.length()").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void fotoSinVegetacionPideNuevasFotos() throws Exception {
        potatoWithEarlyBlight();
        mvc.perform(multipart("/api/analyses").file(file("pared.jpg", TestImages.gray(600, 600))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_MORE_PHOTOS"));
    }

    @Test
    void analisisInexistenteDevuelve404() throws Exception {
        mvc.perform(post("/api/analyses/00000000-0000-0000-0000-000000000000/quick-report"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/analyses/../../etc/quick-report")).andExpect(status().is4xxClientError());
    }
}
