package ai.verdant.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Servidor local que simula GBIF (/species/match) y POWO (/search) para las pruebas. */
public class FakeSourcesServer implements AutoCloseable {

    public record Recorded(String method, String path, String query) { }

    private final HttpServer server;
    public final List<Recorded> requests = new CopyOnWriteArrayList<>();

    public FakeSourcesServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void handle(HttpExchange ex) throws IOException {
        ex.getRequestBody().readAllBytes();
        String path = ex.getRequestURI().getPath();
        requests.add(new Recorded(ex.getRequestMethod(), path, ex.getRequestURI().getQuery()));
        int status = 200;
        String response;
        if (path.endsWith("/species/match")) {
            response = "{\"usageKey\":2930137,\"scientificName\":\"Solanum lycopersicum L.\",\"canonicalName\":\"Solanum lycopersicum\","
                    + "\"rank\":\"SPECIES\",\"status\":\"ACCEPTED\",\"confidence\":99,\"matchType\":\"EXACT\","
                    + "\"kingdom\":\"Plantae\",\"family\":\"Solanaceae\",\"genus\":\"Solanum\"}";
        } else if (path.endsWith("/search")) {
            response = "{\"results\":[{\"name\":\"Solanum lycopersicum\",\"author\":\"L.\",\"family\":\"Solanaceae\","
                    + "\"rank\":\"Species\",\"accepted\":true,\"fqId\":\"urn:lsid:ipni.org:names:test-0001\"}]}";
        } else {
            status = 404;
            response = "{}";
        }
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
