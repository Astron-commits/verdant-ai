package ai.verdant.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import ai.verdant.analysis.SpeciesKeyMatcher.KeyResult;
import ai.verdant.analysis.SpeciesKeyMatcher.Status;
import ai.verdant.knowledge.KnowledgeRetrievalService;
import ai.verdant.knowledge.KnowledgeSnapshots.SpeciesInfo;
import ai.verdant.web.TestDb;

/** Clave de identificación contra las 25 fichas reales de la base local (con sus rasgos). */
@SpringBootTest
class SpeciesKeyMatcherIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        TestDb.sqlite(r, "key");
    }

    @Autowired SpeciesKeyMatcher matcher;
    @Autowired KnowledgeRetrievalService knowledge;

    private KeyResult run(Long declared, Map<String, String> traits) {
        return matcher.identify(new Observation(declared, traits, List.of(), List.of(), List.of(), null, false),
                knowledge.allSpecies());
    }

    private long id(String name) {
        return knowledge.allSpecies().stream().filter(s -> s.scientificName().equals(name)).findFirst()
                .map(SpeciesInfo::id).orElseThrow();
    }

    @Test
    void todasLasFichasTienenRasgos() {
        assertThat(knowledge.allSpecies()).allSatisfy(s -> assertThat(s.traits()).isNotEmpty());
    }

    @Test
    void sinDatosEsInsuficiente() {
        KeyResult r = run(null, Map.of());
        assertThat(r.status()).isEqualTo(Status.INSUFICIENTE);
        assertThat(r.candidates()).isEmpty();
    }

    @Test
    void pocosRasgosDanIdentificacionIncierta() {
        KeyResult r = run(null, Map.of("leafType", "simple"));
        assertThat(r.status()).isEqualTo(Status.INCIERTA);
        assertThat(r.candidates()).hasSizeBetween(1, 3);
    }

    @Test
    void rasgosSuficientesDanIdentificacionProbable() {
        KeyResult r = run(null, Map.of("habit", "roseta", "leafTexture", "carnosa", "spines", "si",
                "leafMargin", "dentado"));
        assertThat(r.status()).isEqualTo(Status.PROBABLE);
        assertThat(r.candidates().get(0).species().scientificName()).isEqualTo("Aloe vera");
    }

    @Test
    void especieDeclaradaCoherenteSeConfirma() {
        KeyResult r = run(id("Citrus × limon"), Map.of("aroma", "si", "spines", "si", "fruit", "citrico"));
        assertThat(r.status()).isEqualTo(Status.CONFIRMADA);
    }

    @Test
    void especieDeclaradaConContradiccionesEsIncierta() {
        KeyResult r = run(id("Solanum lycopersicum"), Map.of("leafType", "simple", "habit", "arbol"));
        assertThat(r.status()).isEqualTo(Status.INCIERTA);
        assertThat(r.candidates().get(0).conflicts()).hasSize(2);
    }
}
