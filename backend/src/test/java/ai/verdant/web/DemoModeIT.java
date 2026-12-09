package ai.verdant.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import ai.verdant.support.TestImages;
import tools.jackson.databind.ObjectMapper;

/** Modo demostración sin claves: el resto del flujo es real y todo se marca como demostración. */
@SpringBootTest
@AutoConfigureMockMvc
class DemoModeIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        TestDb.sqlite(r, "demo");
        r.add("verdant.ai.demo-mode", () -> "true");
        r.add("verdant.ai.gemini.api-key", () -> "");
        r.add("verdant.ai.deepseek.api-key", () -> "");
        r.add("verdant.search.gbif-enabled", () -> "false");
        r.add("verdant.search.powo-enabled", () -> "false");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test
    void demoRecorreElFlujoYAvisa() throws Exception {
        String body = mvc.perform(multipart("/api/analyses").file(new MockMultipartFile("images", "a.webp",
                        "image/png", TestImages.image("png", 400, 400))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demo").value(true))
                .andExpect(jsonPath("$.notices[0]").value(org.hamcrest.Matchers.startsWith("MODO DEMOSTRACIÓN")))
                .andExpect(jsonPath("$.causes[0].name").value("Tizón temprano (alternariosis)"))
                .andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(body).path("analysisId").asString();
        mvc.perform(post("/api/analyses/" + id + "/quick-report"))
                .andExpect(jsonPath("$.reasoningProvider").value("Base local VERDANT (sin DeepSeek)"))
                .andExpect(jsonPath("$.notices[?(@ =~ /.*DEEPSEEK_API_KEY.*/)]").exists());
        mvc.perform(get("/api/analyses/" + id + "/report.pdf")).andExpect(status().isConflict());
        mvc.perform(post("/api/analyses/" + id + "/complete-report"))
                .andExpect(jsonPath("$.differential[0].name").value("Tizón temprano (alternariosis)"));
        byte[] pdf = mvc.perform(get("/api/analyses/" + id + "/report.pdf")).andReturn().getResponse()
                .getContentAsByteArray();
        try (PdfReader reader = new PdfReader(pdf)) {
            assertThat(reader.getNumberOfPages()).isLessThanOrEqualTo(2);
        }
    }
}
