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

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import ai.verdant.support.FakeSourcesServer;
import ai.verdant.support.TestImages;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Flujo completo PLANTEAR -> informe rápido -> informe completo -> PDF con el análisis
 * local (sin IA). GBIF y POWO se simulan con un servidor local.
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

    static final String TOMATO_OBSERVATION = """
            {"traits": {"habit": "hierba", "leafType": "compuesta", "leafMargin": "dentado",
                        "aroma": "si", "flowerColor": "amarilla", "fruit": "baya"},
             "symptoms": ["manchas_concentricas"], "locations": ["hojas_inferiores"],
             "context": ["exterior"], "extent": "varias", "noSymptoms": false,
             "codigoInventado": "ignorado"}
            """;

    private MockMultipartFile file(String name, byte[] bytes) {
        return new MockMultipartFile("images", name, "image/jpeg", bytes);
    }

    @Test
    void flujoCompletoConBaseLocal() throws Exception {
        MvcResult res = mvc.perform(multipart("/api/analyses")
                        .file(file("general.jpg", TestImages.leaf(900, 700, false, 0)))
                        .file(file("sintomas.jpg", TestImages.leaf(900, 700, false, 25)))
                        .param("slots", "1").param("slots", "3")
                        .param("observation", TOMATO_OBSERVATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.identification.status").value("PROBABLE"))
                .andExpect(jsonPath("$.identification.candidates[0].scientificName").value("Solanum lycopersicum"))
                .andExpect(jsonPath("$.identification.candidates[0].conflicts.length()").value(0))
                .andExpect(jsonPath("$.causes[0].name").value("Tizón temprano (alternariosis)"))
                .andExpect(jsonPath("$.causes[0].status").value("SOSPECHADA"))
                .andExpect(jsonPath("$.health.status").value("ATENCION"))
                .andExpect(jsonPath("$.symptoms[0].origin").value("REPORTADO"))
                .andExpect(jsonPath("$.symptoms[?(@.origin=='INDICIO_IMAGEN')]").exists())
                .andExpect(jsonPath("$.imageAnalysis.length()").value(2))
                .andExpect(jsonPath("$.imageAnalysis[1].indicators[0].code").value("ZONAS_OSCURAS"))
                .andExpect(jsonPath("$.method.identificacion").exists())
                .andReturn();
        String body = res.getResponse().getContentAsString();
        assertThat(body).doesNotContain("CONFIRMADO").doesNotContainIgnoringCase("gemini")
                .doesNotContainIgnoringCase("deepseek");
        JsonNode result = mapper.readTree(body);
        String id = result.path("analysisId").asString();
        // Las recomendaciones proceden de las fichas de la base local.
        assertThat(result.path("mainRecommendation").asString()).contains("tizón temprano");
        assertThat(result.path("sources").toString()).contains("BASE_LOCAL");

        MvcResult quick = mvc.perform(post("/api/analyses/" + id + "/quick-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identificationStatus").value("PROBABLE"))
                .andExpect(jsonPath("$.causes[0].name").value("Tizón temprano (alternariosis)"))
                .andReturn();
        assertThat(quick.getResponse().getContentAsString()).contains("sin inteligencia artificial");

        MvcResult complete = mvc.perform(post("/api/analyses/" + id + "/complete-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.externalSources[?(@.sourceCode=='GBIF')].ok").value(true))
                .andExpect(jsonPath("$.externalSources[?(@.sourceCode=='POWO')].ok").value(true))
                .andExpect(jsonPath("$.differential[0].status").value("SOSPECHADA"))
                .andReturn();
        JsonNode c = mapper.readTree(complete.getResponse().getContentAsString());
        assertThat(c.path("treatments").size()).isGreaterThan(0);
        assertThat(c.path("bibliography").toString()).contains("\"kind\":\"API\"")
                .contains("https://www.gbif.org/species/2930137");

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
    void sinObservacionNoSeIdentificaNiSeInventaDiagnostico() throws Exception {
        MvcResult res = mvc.perform(multipart("/api/analyses").file(file("hoja.jpg", TestImages.leaf(800, 600, false, 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.identification.status").value("INSUFICIENTE"))
                .andExpect(jsonPath("$.identification.candidates.length()").value(0))
                .andExpect(jsonPath("$.causes.length()").value(0))
                .andExpect(jsonPath("$.health.status").value("INDETERMINADO"))
                .andReturn();
        String id = mapper.readTree(res.getResponse().getContentAsString()).path("analysisId").asString();
        // Los informes funcionan aunque no haya especie identificada.
        mvc.perform(post("/api/analyses/" + id + "/quick-report")).andExpect(status().isOk())
                .andExpect(jsonPath("$.identification").value(org.hamcrest.Matchers.containsString("no identificada")));
        mvc.perform(post("/api/analyses/" + id + "/complete-report")).andExpect(status().isOk());
        mvc.perform(get("/api/analyses/" + id + "/report.pdf")).andExpect(status().isOk());
    }

    @Test
    void plantaSanaDeclaradaYConfirmada() throws Exception {
        String obs = """
                {"declaredSpeciesId": %d, "traits": {"habit": "roseta", "leafTexture": "carnosa", "spines": "si"},
                 "noSymptoms": true}
                """.formatted(speciesId("Aloe vera"));
        mvc.perform(multipart("/api/analyses").file(file("aloe.jpg", TestImages.leaf(800, 600, false, 0)))
                        .param("observation", obs))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identification.status").value("CONFIRMADA"))
                .andExpect(jsonPath("$.identification.candidates[0].declared").value(true))
                .andExpect(jsonPath("$.health.status").value("BUENA"))
                .andExpect(jsonPath("$.causes.length()").value(0));
    }

    @Test
    void fotoSinVegetacionPideNuevasFotos() throws Exception {
        mvc.perform(multipart("/api/analyses").file(file("pared.jpg", TestImages.gray(600, 600)))
                        .param("observation", TOMATO_OBSERVATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_MORE_PHOTOS"))
                .andExpect(jsonPath("$.requestedPhotos.length()").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void observacionParcialSeAcepta() throws Exception {
        mvc.perform(multipart("/api/analyses").file(file("hoja.jpg", TestImages.leaf(600, 600, false, 0)))
                        .param("observation", "{\"traits\": {\"flowerColor\": \"naranja\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identification.status").value("INCIERTA"));
    }

    @Test
    void observacionInvalidaSeRechaza() throws Exception {
        mvc.perform(multipart("/api/analyses").file(file("hoja.jpg", TestImages.leaf(600, 600, false, 0)))
                        .param("observation", "{no es json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void analisisInexistenteDevuelve404() throws Exception {
        mvc.perform(post("/api/analyses/00000000-0000-0000-0000-000000000000/quick-report"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/analyses/../../etc/quick-report")).andExpect(status().is4xxClientError());
    }

    private long speciesId(String scientificName) throws Exception {
        String json = mvc.perform(get("/api/knowledge/species-index")).andReturn().getResponse().getContentAsString();
        for (JsonNode n : mapper.readTree(json)) {
            if (n.path("scientificName").asString().equals(scientificName)) return n.path("id").asLong();
        }
        throw new AssertionError("especie no encontrada: " + scientificName);
    }
}
