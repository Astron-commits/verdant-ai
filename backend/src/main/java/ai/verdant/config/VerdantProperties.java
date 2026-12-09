package ai.verdant.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración central de VERDANT AI. Todos los valores se pueden sobrescribir
 * con variables de entorno (ver .env.example).
 */
@ConfigurationProperties(prefix = "verdant")
public record VerdantProperties(
        Ai ai,
        Search search,
        Upload upload,
        Security security,
        Knowledge knowledge) {

    public record Ai(
            @DefaultValue("false") boolean demoMode,
            @DefaultValue("gemini") String visionProvider,
            @DefaultValue("deepseek") String reasoningProvider,
            Gemini gemini,
            DeepSeek deepseek) {
    }

    public record Gemini(
            String apiKey,
            @DefaultValue("gemini-3.8-flash") String model,
            @DefaultValue("https://generativelanguage.googleapis.com/v1beta") String baseUrl,
            @DefaultValue("60") int timeoutSeconds) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public record DeepSeek(
            String apiKey,
            @DefaultValue("https://api.deepseek.com") String baseUrl,
            @DefaultValue("deepseek-flash") String quickModel,
            @DefaultValue("deepseek-v4-pro") String completeModel,
            @DefaultValue("45") int timeoutSeconds,
            @DefaultValue("120") int completeTimeoutSeconds) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public record Search(
            @DefaultValue("true") boolean gbifEnabled,
            @DefaultValue("https://api.gbif.org/v1") String gbifBaseUrl,
            @DefaultValue("true") boolean powoEnabled,
            @DefaultValue("https://powo.science.kew.org/api/2") String powoBaseUrl,
            @DefaultValue("10") int timeoutSeconds,
            @DefaultValue("VerdantAI/1.0 (proyecto educativo de botanica)") String userAgent,
            @DefaultValue("6") int maxExternalQueries) {
    }

    public record Upload(
            @DefaultValue("8") int maxFileMb,
            @DefaultValue("1600") int maxDimension,
            @DefaultValue("30") int photoRetentionMinutes) {
    }

    public record Security(
            String adminToken,
            @DefaultValue("http://localhost:5173,http://localhost:8080") List<String> allowedOrigins,
            @DefaultValue("10") int analysisRequestsPerMinute,
            @DefaultValue("120") int apiRequestsPerMinute) {
    }

    public record Knowledge(
            @DefaultValue("true") boolean seedOnStartup,
            @DefaultValue("false") boolean scheduledSyncEnabled,
            @DefaultValue("0 0 4 * * SUN") String syncCron,
            @DefaultValue("25") int syncBatchSize) {
    }
}
