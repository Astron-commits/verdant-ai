package ai.verdant.search;

import java.time.Duration;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import ai.verdant.config.HttpClientConfig.RestClientFactory;
import ai.verdant.config.VerdantProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * GBIF — Global Biodiversity Information Facility. API pública y abierta
 * (https://techdocs.gbif.org/en/openapi/). Se usa el servicio de concordancia de
 * nombres para validar taxonomía (familia, género, estado del nombre).
 */
@Component
public class GbifClient implements ExternalSourceClient {

    private final VerdantProperties.Search cfg;
    private final ObjectMapper mapper;
    private final RestClient client;

    public GbifClient(VerdantProperties props, ObjectMapper mapper, RestClientFactory factory) {
        this.cfg = props.search();
        this.mapper = mapper;
        this.client = factory.create(cfg.gbifBaseUrl(), Duration.ofSeconds(cfg.timeoutSeconds()));
    }

    @Override public String code() { return "GBIF"; }
    @Override public String displayName() { return "GBIF — Global Biodiversity Information Facility"; }
    @Override public boolean enabled() { return cfg.gbifEnabled(); }

    /** Resultado de concordancia taxonómica, o null si no hay coincidencia. */
    public record GbifMatch(long usageKey, String scientificName, String canonicalName, String rank,
                            String status, String matchType, int confidence, String kingdom,
                            String family, String genus) { }

    public GbifMatch match(String name) {
        String raw = client.get()
                .uri(b -> b.path("/species/match").queryParam("name", name).queryParam("verbose", "false").build())
                .header("User-Agent", cfg.userAgent())
                .retrieve()
                .body(String.class);
        JsonNode n = mapper.readTree(raw);
        if (!n.has("usageKey") || "NONE".equals(n.path("matchType").asString())) return null;
        return new GbifMatch(n.path("usageKey").asLong(), n.path("scientificName").asString(""),
                n.path("canonicalName").asString(""), n.path("rank").asString(""), n.path("status").asString(""),
                n.path("matchType").asString(""), n.path("confidence").asInt(), n.path("kingdom").asString(""),
                n.path("family").asString(""), n.path("genus").asString(""));
    }

    @Override
    public List<Evidence> lookup(String scientificName) {
        GbifMatch m = match(scientificName);
        if (m == null) return List.of();
        String snippet = String.format(
                "Nombre en GBIF: %s (rango %s, estado %s). Reino %s, familia %s, género %s. "
                        + "Tipo de concordancia %s con confianza %d/100.",
                m.scientificName(), m.rank(), m.status(), m.kingdom(), m.family(), m.genus(), m.matchType(),
                m.confidence());
        return List.of(new Evidence(code(), displayName(), "GBIF: " + m.scientificName(),
                "https://www.gbif.org/species/" + m.usageKey(), snippet, scientificName));
    }
}
