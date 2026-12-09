package ai.verdant.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Servidor HTTP local que simula Gemini, DeepSeek, GBIF y POWO en las pruebas.
 * Las respuestas son DATOS DE PRUEBA, no resultados reales de esos servicios.
 */
public class FakeProviderServer implements AutoCloseable {

    public record Recorded(String method, String path, String query, String body, String apiKeyHeader,
                           String authHeader) { }

    private final HttpServer server;
    public final List<Recorded> requests = new CopyOnWriteArrayList<>();
    public volatile int geminiStatus = 200;
    public volatile int deepseekStatus = 200;

    public static final String VISION_JSON = """
            {"isPlant": true,
             "imageQuality": {"sufficient": true, "issues": [], "requestedPhotos": []},
             "candidates": [
               {"commonName": "Rosal de China", "scientificName": "Rosa chinensis", "family": "Rosaceae", "genus": "Rosa",
                "confidence": 0.55, "keyFeatures": ["Hojas imparipinnadas con 5 folíolos", "Aguijones en el tallo"]},
               {"commonName": "Rosal de Francia", "scientificName": "Rosa gallica", "family": "Rosaceae", "genus": "Rosa",
                "confidence": 0.30, "keyFeatures": ["Folíolos más redondeados"]}],
             "distinguishingFeatures": "La forma de los folíolos y el número de pétalos distinguen ambas especies.",
             "morphology": {"leaves": "Hojas compuestas con folíolos aserrados", "flowersOrFruits": "No visibles", "habit": "Arbusto"},
             "symptoms": [
               {"description": "Manchas negras circulares de borde fimbriado", "location": "Haz de las hojas", "category": "FUNGAL", "severity": "moderada", "imageIndex": 3},
               {"description": "Amarillamiento alrededor de las manchas y caída de hojas", "location": "Hojas inferiores", "category": "UNKNOWN", "severity": "leve", "imageIndex": 3}],
             "health": {"status": "ATTENTION", "rationale": "Manchas foliares con defoliación.", "confidence": 0.7},
             "summary": "Rosal con manchas negras y defoliación."}
            """;

    public static final String REASONING_JSON = """
            {"executiveSummary": "Rosal con síntomas compatibles con mancha negra; se recomienda confirmar.",
             "generalAssessment": "Síntomas foliares de origen probablemente fúngico.",
             "healthStatus": "ATTENTION", "confidence": 0.66,
             "speciesCharacteristics": "Arbusto con aguijones y hojas imparipinnadas.",
             "causes": [
               {"name": "Mancha negra del rosal", "type": "HONGO", "likelihood": "ALTA", "status": "CONFIRMADO",
                "evidenceFor": "Manchas negras de borde fimbriado con amarillamiento.", "evidenceAgainst": "Sin examen del envés.",
                "sourceIds": ["S2", "S99"], "knowledgeId": "D5"},
               {"name": "Exceso de riego", "type": "WATERING", "likelihood": "BAJA", "status": "HIPOTESIS",
                "evidenceFor": "Amarillamiento.", "evidenceAgainst": "Las manchas no son típicas.", "sourceIds": [], "knowledgeId": ""}],
             "differentialNotes": "La mancha negra tiene borde fimbriado; el exceso de riego no produce manchas definidas.",
             "mainRecommendation": "Retira las hojas afectadas y riega a la base.",
             "treatments": ["Eliminar hojas afectadas", "Fungicida autorizado si persiste"],
             "prevention": ["Riego a la base", "Recoger hojas caídas"],
             "additionalInfoNeeded": ["Foto del envés"]}
            """;

    public FakeProviderServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void handle(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String path = ex.getRequestURI().getPath();
        requests.add(new Recorded(ex.getRequestMethod(), path, ex.getRequestURI().getQuery(), body,
                ex.getRequestHeaders().getFirst("x-goog-api-key"), ex.getRequestHeaders().getFirst("Authorization")));
        int status = 200;
        String response;
        if (path.contains(":generateContent")) {
            status = geminiStatus;
            response = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":" + quote(VISION_JSON) + "}]}}]}";
        } else if (path.endsWith("/chat/completions")) {
            status = deepseekStatus;
            response = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":" + quote(REASONING_JSON) + "}}]}";
        } else if (path.endsWith("/species/match")) {
            response = "{\"usageKey\":1000001,\"scientificName\":\"Rosa chinensis Jacq.\",\"canonicalName\":\"Rosa chinensis\","
                    + "\"rank\":\"SPECIES\",\"status\":\"ACCEPTED\",\"confidence\":97,\"matchType\":\"EXACT\","
                    + "\"kingdom\":\"Plantae\",\"family\":\"Rosaceae\",\"genus\":\"Rosa\"}";
        } else if (path.endsWith("/search")) {
            response = "{\"results\":[{\"name\":\"Rosa chinensis\",\"author\":\"Jacq.\",\"family\":\"Rosaceae\","
                    + "\"rank\":\"Species\",\"accepted\":true,\"fqId\":\"urn:lsid:ipni.org:names:test-0001\"}]}";
        } else {
            status = 404;
            response = "{}";
        }
        if (status != 200) response = "{\"error\":{\"message\":\"simulated\"}}";
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
