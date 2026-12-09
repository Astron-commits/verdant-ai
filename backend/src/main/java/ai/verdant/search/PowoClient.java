package ai.verdant.search;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import ai.verdant.config.HttpClientConfig.RestClientFactory;
import ai.verdant.config.VerdantProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Plants of the World Online (Royal Botanic Gardens, Kew). Se consulta el
 * servicio público de búsqueda que usa la propia web de POWO, con un volumen
 * muy bajo de peticiones y caché de 7 días. Solo aplica a plantas.
 */
@Component
public class PowoClient implements ExternalSourceClient {

    private final VerdantProperties.Search cfg;
    private final ObjectMapper mapper;
    private final RestClient client;

    public PowoClient(VerdantProperties props, ObjectMapper mapper, RestClientFactory factory) {
        this.cfg = props.search();
        this.mapper = mapper;
        this.client = factory.create(cfg.powoBaseUrl(), Duration.ofSeconds(cfg.timeoutSeconds()));
    }

    @Override public String code() { return "POWO"; }
    @Override public String displayName() { return "Plants of the World Online (Kew)"; }
    @Override public boolean enabled() { return cfg.powoEnabled(); }

    @Override
    public List<Evidence> lookup(String scientificName) {
        String raw = client.get()
                .uri(b -> b.path("/search").queryParam("q", scientificName).queryParam("perPage", "3").build())
                .header("User-Agent", cfg.userAgent())
                .retrieve()
                .body(String.class);
        JsonNode root = mapper.readTree(raw);
        List<Evidence> out = new ArrayList<>();
        for (JsonNode r : root.path("results")) {
            String name = r.path("name").asString("");
            if (!name.equalsIgnoreCase(scientificName.trim())) continue;
            String fqId = r.path("fqId").asString("");
            if (fqId.isBlank()) continue;
            String snippet = String.format("POWO: %s %s — familia %s, rango %s, nombre %s.",
                    name, r.path("author").asString(""), r.path("family").asString("?"),
                    r.path("rank").asString("?"), r.path("accepted").asBoolean(false) ? "aceptado" : "no aceptado (sinónimo)");
            out.add(new Evidence(code(), displayName(), "POWO: " + name,
                    "https://powo.science.kew.org/taxon/" + fqId, snippet, scientificName));
            if (out.size() >= 2) break;
        }
        return out;
    }
}
