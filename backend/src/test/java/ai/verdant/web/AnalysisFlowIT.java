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

import ai.verdant.support.FakeProviderServer;
import ai.verdant.support.TestImages;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Flujo completo PLANTEAR -> informe rápido -> informe completo -> PDF, con Gemini,
 * DeepSeek, GBIF y POWO simulados por un servidor local (no se usan las APIs reales).
 */
@SpringBootTest
@AutoConfigureMockMvc
class AnalysisFlowIT {

    static FakeProviderServer fake;

    static {
        try {
            fake = new FakeProviderServer();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        TestDb.sqlite(r, "flow");
        r.add("verdant.ai.gemini.api-key", () -> "test-gemini-key");
        r.add("verdant.ai.gemini.base-url", () -> fake.baseUrl() + "/v1beta");
        r.add("verdant.ai.deepseek.api-key", () -> "test-deepseek-key");
        r.add("verdant.ai.deepseek.base-url", () -> fake.baseUrl());
        r.add("verdant.search.gbif-base-url", () -> fake.baseUrl() + "/gbif");
        r.add("verdant.search.powo-base-url", () -> fake.baseUrl() + "/powo");
    }

    @AfterAll
    static void stop() {
        fake.close();
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private MockMultipartFile img(String name, String format, int size) {
        return new MockMultipartFile("images", name, "image/" + format, TestImages.image(format, size, size));
    }

    @Test
    void flujoCompletoConProveedoresSimulados() throws Exception {
        MvcResult res = mvc.perform(multipart("/api/analyses")
                        .file(img("general.jpg", "jpg", 640)).file(img("sintomas.png", "png", 500))
                        .param("slots", "1").param("slots", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.demo").value(false))
                .andExpect(jsonPath("$.identification.ambiguous").value(true))
                .andExpect(jsonPath("$.message").value("Estas son las especies más compatibles con las fotografías."))
                .andExpect(jsonPath("$.identification.candidates.length()").value(2))
                .andExpect(jsonPath("$.identification.candidates[0].inKnowledgeBase").value(true))
                .andExpect(jsonPath("$.causes[0].name").value("Mancha negra del rosal"))
                .andExpect(jsonPath("$.causes[0].status").value("HIPOTESIS"))
                .andReturn();
        JsonNode result = mapper.readTree(res.getResponse().getContentAsString());
        String id = result.path("analysisId").asString();

        // Solicitud a Gemini: clave en cabecera (no en URL), imágenes en línea y modelo configurable.
        FakeProviderServer.Recorded gemini = fake.requests.stream()
                .filter(r -> r.path().contains(":generateContent")).findFirst().orElseThrow();
        assertThat(gemini.apiKeyHeader()).isEqualTo("test-gemini-key");
        assertThat(gemini.query()).isNull();
        assertThat(gemini.path()).isEqualTo("/v1beta/models/gemini-3.8-flash:generateContent");
        assertThat(gemini.body()).contains("inline_data").contains("Zona con síntomas o anomalías");

        // Mismas fotografías: se reutiliza la caché y no se vuelve a llamar a Gemini.
        long before = fake.requests.stream().filter(r -> r.path().contains(":generateContent")).count();
        mvc.perform(multipart("/api/analyses")
                        .file(img("general.jpg", "jpg", 640)).file(img("sintomas.png", "png", 500))
                        .param("slots", "1").param("slots", "3"))
                .andExpect(status().isOk());
        assertThat(fake.requests.stream().filter(r -> r.path().contains(":generateContent")).count()).isEqualTo(before);

        // Informe rápido con DeepSeek simulado.
        MvcResult quick = mvc.perform(post("/api/analyses/" + id + "/quick-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reasoningProvider").value("DeepSeek (deepseek-flash)"))
                .andExpect(jsonPath("$.causes[0].name").value("Mancha negra del rosal"))
                .andReturn();
        String quickBody = quick.getResponse().getContentAsString();
        // Nunca se presenta una causa como confirmada aunque el modelo lo diga.
        assertThat(quickBody).doesNotContain("CONFIRMADO");
        FakeProviderServer.Recorded ds = fake.requests.stream()
                .filter(r -> r.path().endsWith("/chat/completions")).findFirst().orElseThrow();
        assertThat(ds.authHeader()).isEqualTo("Bearer test-deepseek-key");
        assertThat(ds.body()).contains("\"json_object\"").doesNotContain("inline_data");

        // Informe completo: consulta GBIF y POWO (simulados) y descarta citas inventadas (S99).
        MvcResult complete = mvc.perform(post("/api/analyses/" + id + "/complete-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reasoningProvider").value("DeepSeek (deepseek-v4-pro)"))
                .andExpect(jsonPath("$.externalSources[?(@.sourceCode=='GBIF')].ok").value(true))
                .andExpect(jsonPath("$.externalSources[?(@.sourceCode=='POWO')].ok").value(true))
                .andReturn();
        JsonNode c = mapper.readTree(complete.getResponse().getContentAsString());
        assertThat(c.path("differential").get(0).path("status").asString()).isEqualTo("HIPOTESIS");
        assertThat(c.toString()).doesNotContain("S99");
        assertThat(c.path("bibliography").toString()).contains("\"kind\":\"API\"")
                .contains("https://www.gbif.org/species/1000001")
                .contains("https://powo.science.kew.org/taxon/urn:lsid:ipni.org:names:test-0001");

        // PDF: visualizable (inline) y descargable (attachment), máximo dos páginas A4.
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
    void errorDelProveedorSeInformaYPermiteReintentar() throws Exception {
        fake.geminiStatus = 429;
        try {
            mvc.perform(multipart("/api/analyses").file(img("otra.png", "png", 420)))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.retryable").value(true))
                    .andExpect(jsonPath("$.provider").value("Gemini"));
        } finally {
            fake.geminiStatus = 200;
        }
    }

    @Test
    void analisisInexistenteDevuelve404() throws Exception {
        mvc.perform(post("/api/analyses/00000000-0000-0000-0000-000000000000/quick-report"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/analyses/../../etc/quick-report")).andExpect(status().is4xxClientError());
    }
}
