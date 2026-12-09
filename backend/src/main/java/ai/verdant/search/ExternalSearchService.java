package ai.verdant.search;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;

import ai.verdant.config.VerdantProperties;
import jakarta.annotation.PreDestroy;

/**
 * Búsqueda especializada: solo consulta fuentes registradas con API pública,
 * con consultas específicas (nombres científicos), en paralelo, con límite de
 * tiempo, caché y eliminación de duplicados.
 */
@Service
public class ExternalSearchService {

    private static final Logger log = LoggerFactory.getLogger(ExternalSearchService.class);

    private final List<ExternalSourceClient> clients;
    private final Cache<String, List<Evidence>> cache;
    private final VerdantProperties.Search cfg;
    private final ExecutorService executor = Executors.newFixedThreadPool(6);

    public ExternalSearchService(List<ExternalSourceClient> clients, Cache<String, List<Evidence>> externalSearchCache,
                                 VerdantProperties props) {
        this.clients = clients;
        this.cache = externalSearchCache;
        this.cfg = props.search();
    }

    public record Outcome(List<Evidence> evidence, List<SourceStatus> statuses) { }

    /**
     * @param plantNames  nombres científicos de plantas candidatas
     * @param agentNames  nombres científicos de agentes causales (hongos, bacterias, insectos...)
     */
    public Outcome search(List<String> plantNames, List<String> agentNames) {
        record Task(ExternalSourceClient client, String term) { }
        List<Task> tasks = new ArrayList<>();
        // Primero las plantas en todas las fuentes, después los agentes causales (solo GBIF cubre hongos,
        // bacterias e insectos); así el límite de consultas no deja fuera a ninguna fuente.
        for (String p : plantNames) {
            for (ExternalSourceClient c : clients) if (c.enabled()) tasks.add(new Task(c, p));
        }
        for (String a : agentNames) {
            for (ExternalSourceClient c : clients) if (c.enabled() && c.code().equals("GBIF")) tasks.add(new Task(c, a));
        }
        if (tasks.size() > cfg.maxExternalQueries()) tasks = tasks.subList(0, cfg.maxExternalQueries());

        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (ExternalSourceClient c : clients) {
            names.put(c.code(), c.displayName());
            if (!c.enabled()) errors.put(c.code(), "Desactivada en la configuración");
        }
        List<CompletableFuture<List<Evidence>>> futures = new ArrayList<>();
        for (Task t : tasks) {
            counts.putIfAbsent(t.client().code(), new int[]{0});
            String key = t.client().code() + "|" + t.term().toLowerCase().trim();
            futures.add(CompletableFuture.supplyAsync(() -> {
                List<Evidence> cached = cache.getIfPresent(key);
                if (cached != null) return cached;
                List<Evidence> found = t.client().lookup(t.term());
                cache.put(key, found);
                return found;
            }, executor).orTimeout(cfg.timeoutSeconds() + 2L, TimeUnit.SECONDS).exceptionally(ex -> {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                log.info("Fuente {} no disponible para '{}': {}", t.client().code(), t.term(), cause.toString());
                synchronized (errors) {
                    errors.put(t.client().code(), "No respondió o no es accesible desde este servidor");
                }
                return List.of();
            }));
        }
        LinkedHashSet<String> seenUrls = new LinkedHashSet<>();
        List<Evidence> evidence = new ArrayList<>();
        for (CompletableFuture<List<Evidence>> f : futures) {
            for (Evidence e : f.join()) {
                if (seenUrls.add(e.url())) {
                    evidence.add(e);
                    counts.computeIfAbsent(e.sourceCode(), k -> new int[]{0})[0]++;
                }
            }
        }
        List<SourceStatus> statuses = new ArrayList<>();
        for (Map.Entry<String, String> n : names.entrySet()) {
            int found = counts.containsKey(n.getKey()) ? counts.get(n.getKey())[0] : 0;
            String err = errors.get(n.getKey());
            boolean queried = counts.containsKey(n.getKey());
            boolean ok = queried && (err == null || found > 0);
            String msg = !queried && err == null ? "Sin consultas necesarias"
                    : err != null && found == 0 ? err
                    : found + " resultado(s)";
            statuses.add(new SourceStatus(n.getKey(), n.getValue(), ok, found, msg));
        }
        return new Outcome(evidence, statuses);
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
