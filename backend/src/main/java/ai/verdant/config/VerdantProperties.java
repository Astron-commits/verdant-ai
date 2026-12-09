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
        Analysis analysis,
        Search search,
        Upload upload,
        Security security,
        Knowledge knowledge,
        Vision vision) {

    /** Límites del análisis local (protección del servidor gratuito). */
    public record Analysis(
            @DefaultValue("2") int maxConcurrent,
            @DefaultValue("400") int maxPerDay) {
    }

    public record Search(
            @DefaultValue("true") boolean gbifEnabled,
            @DefaultValue("https://api.gbif.org/v1") String gbifBaseUrl,
            @DefaultValue("true") boolean powoEnabled,
            @DefaultValue("https://powo.science.kew.org/api/2") String powoBaseUrl,
            @DefaultValue("10") int timeoutSeconds,
            @DefaultValue("VerdantAI/2.0 (proyecto educativo de botanica)") String userAgent,
            @DefaultValue("6") int maxExternalQueries) {
    }

    public record Upload(
            @DefaultValue("8") int maxFileMb,
            @DefaultValue("1280") int maxDimension,
            @DefaultValue("30") int photoRetentionMinutes) {
    }

    public record Security(
            String adminToken,
            @DefaultValue("http://localhost:5173,http://localhost:8080") List<String> allowedOrigins,
            @DefaultValue("10") int analysisRequestsPerMinute,
            @DefaultValue("120") int apiRequestsPerMinute,
            @DefaultValue("30") int analysesPerDayPerIp) {
    }

    public record Knowledge(
            @DefaultValue("true") boolean seedOnStartup,
            @DefaultValue("false") boolean scheduledSyncEnabled,
            @DefaultValue("0 0 4 * * SUN") String syncCron,
            @DefaultValue("25") int syncBatchSize) {
    }

    /** Carpeta con los modelos de reconocimiento (scripts/download-models.sh). */
    public record Vision(@DefaultValue("models") String modelsDir) {
    }
}
