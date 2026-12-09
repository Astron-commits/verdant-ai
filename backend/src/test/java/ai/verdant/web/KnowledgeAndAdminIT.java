package ai.verdant.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import ai.verdant.support.TestImages;

/** Estado del servicio, validación de archivos, base botánica, auditoría, administración y límites. */
@SpringBootTest
@AutoConfigureMockMvc
class KnowledgeAndAdminIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        TestDb.sqlite(r, "knowledge");
        r.add("verdant.security.analyses-per-day-per-ip", () -> "4");
        r.add("verdant.security.admin-token", () -> "secreto-de-prueba");
        r.add("verdant.security.analysis-requests-per-minute", () -> "3");
        r.add("verdant.search.gbif-enabled", () -> "false");
        r.add("verdant.search.powo-enabled", () -> "false");
    }

    @Autowired MockMvc mvc;

    @Test
    void estadoIndicaAnalisisLocalSinDatosSensibles() throws Exception {
        mvc.perform(get("/api/status"))
                .andExpect(jsonPath("$.analysisAvailable").value(true))
                .andExpect(jsonPath("$.analysisMode").value("LOCAL"))
                .andExpect(jsonPath("$.adminToken").doesNotExist());
        String body = mvc.perform(get("/api/status")).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(body).doesNotContain("secreto-de-prueba");
    }

    @Test
    void catalogoDeObservacionYAuditoria() throws Exception {
        mvc.perform(get("/api/knowledge/observation-catalog"))
                .andExpect(jsonPath("$.traits.length()").value(10))
                .andExpect(jsonPath("$.symptomGroups[0].items[0].code").value("manchas_concentricas"));
        mvc.perform(get("/api/knowledge/species-index"))
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(25)));
        mvc.perform(get("/api/knowledge/audit"))
                .andExpect(jsonPath("$.species").value(org.hamcrest.Matchers.greaterThanOrEqualTo(25)))
                .andExpect(jsonPath("$.incomplete").isArray());
    }

    @Test
    void escrituraPublicaNoPermitida() throws Exception {
        mvc.perform(post("/api/knowledge/species").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/api/admin/knowledge/sync-gbif")).andExpect(status().isUnauthorized());
    }

    @Test
    void archivoInvalidoDevuelveMensajeClaro() throws Exception {
        mvc.perform(multipart("/api/analyses").file(new MockMultipartFile("images", "virus.jpg", "image/jpeg",
                        "MZ-ejecutable".getBytes())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"))
                .andExpect(jsonPath("$.details[0]").value(org.hamcrest.Matchers.containsString("formato no admitido")));
    }

    @Test
    void baseBotanicaConsultable() throws Exception {
        mvc.perform(get("/api/knowledge/stats"))
                .andExpect(jsonPath("$.species").value(org.hamcrest.Matchers.greaterThanOrEqualTo(25)))
                .andExpect(jsonPath("$.diseases").value(27))
                .andExpect(jsonPath("$.pests").value(12))
                .andExpect(jsonPath("$.sources").value(13));
        mvc.perform(get("/api/knowledge/species").param("q", "tomate"))
                .andExpect(jsonPath("$.items[0].scientificName").value("Solanum lycopersicum"));
        mvc.perform(get("/api/knowledge/diseases").param("q", "Botrytis"))
                .andExpect(jsonPath("$.items[0].name").value("Moho gris (podredumbre gris)"));
        mvc.perform(get("/api/knowledge/pests").param("q", "araña"))
                .andExpect(jsonPath("$.items[0].scientificName").value("Tetranychus urticae"));
    }

    @Test
    void administracionProtegidaYConControlDeDuplicados() throws Exception {
        String bundle = """
                {"species": [
                  {"scientificName": "Solanum lycopersicum", "commonName": "Tomate", "family": "Solanaceae", "genus": "Solanum"},
                  {"scientificName": "Spinacia oleracea", "commonName": "Espinaca", "family": "Amaranthaceae", "genus": "Spinacia", "sources": ["GBIF", "NOEXISTE"]},
                  {"scientificName": "", "commonName": "Sin nombre", "family": "X", "genus": "Y"}]}
                """;
        mvc.perform(post("/api/admin/knowledge/import").contentType(MediaType.APPLICATION_JSON).content(bundle))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/knowledge/import").header("X-Admin-Token", "secreto-de-prueba")
                        .contentType(MediaType.APPLICATION_JSON).content(bundle))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.skippedDuplicates").value(1))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.warnings[0]").value(org.hamcrest.Matchers.containsString("NOEXISTE")));
    }

    @Test
    void limiteDiarioDeAnalisisPorIp() throws Exception {
        MockMultipartFile f = new MockMultipartFile("images", "a.png", "image/png", "x".getBytes());
        int last = 0;
        for (int i = 0; i < 5; i++) {
            final int n = i;
            last = mvc.perform(multipart("/api/analyses").file(f).with(req -> {
                req.setRemoteAddr("10.7.7.7");
                return req;
            })).andReturn().getResponse().getStatus();
            if (n < 3) Thread.onSpinWait();
        }
        org.assertj.core.api.Assertions.assertThat(last).isEqualTo(429);
    }

    @Test
    void limiteDeSolicitudesDeAnalisis() throws Exception {
        MockMultipartFile f = new MockMultipartFile("images", "a.png", "image/png", "x".getBytes());
        int last = 0;
        for (int i = 0; i < 6; i++) {
            last = mvc.perform(multipart("/api/analyses").file(f).with(req -> {
                req.setRemoteAddr("10.9.9.9");
                return req;
            })).andReturn().getResponse().getStatus();
        }
        org.assertj.core.api.Assertions.assertThat(last).isEqualTo(429);
    }
}
