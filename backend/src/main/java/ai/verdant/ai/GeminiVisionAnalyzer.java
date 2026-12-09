package ai.verdant.ai;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import ai.verdant.ai.model.VisualAnalysis;
import ai.verdant.config.HttpClientConfig.RestClientFactory;
import ai.verdant.config.VerdantProperties;
import ai.verdant.image.PreparedImage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Análisis visual con la API oficial de Gemini (generateContent, REST).
 * La clave se envía en la cabecera x-goog-api-key, nunca en la URL ni al navegador.
 */
@Component
public class GeminiVisionAnalyzer implements VisionAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(GeminiVisionAnalyzer.class);

    private final VerdantProperties.Gemini cfg;
    private final ObjectMapper mapper;
    private final RestClient client;

    public GeminiVisionAnalyzer(VerdantProperties props, ObjectMapper mapper, RestClientFactory factory) {
        this.cfg = props.ai().gemini();
        this.mapper = mapper;
        this.client = factory.create(cfg.baseUrl(), Duration.ofSeconds(cfg.timeoutSeconds()));
    }

    @Override
    public String name() { return "Gemini"; }

    @Override
    public String model() { return cfg.model(); }

    @Override
    public boolean isConfigured() { return cfg.configured(); }

    @Override
    public VisualAnalysis analyze(List<PreparedImage> images) {
        if (!isConfigured()) {
            throw new AiProviderException(name(), AiProviderException.Kind.NOT_CONFIGURED,
                    "Gemini no está configurado: define GEMINI_API_KEY en el archivo .env para analizar fotografías.");
        }
        List<Object> parts = new ArrayList<>();
        parts.add(Map.of("text", "Analiza estas " + images.size() + " fotografía(s) de una misma planta."));
        int idx = 1;
        for (PreparedImage img : images) {
            parts.add(Map.of("text", "Imagen " + idx++ + " — función: " + img.role()));
            parts.add(Map.of("inline_data", Map.of(
                    "mime_type", img.mimeType(),
                    "data", Base64.getEncoder().encodeToString(img.jpegBytes()))));
        }
        Map<String, Object> body = Map.of(
                "system_instruction", Map.of("parts", List.of(Map.of("text", Prompts.VISION_SYSTEM))),
                "contents", List.of(Map.of("role", "user", "parts", parts)),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.2));
        String raw;
        try {
            raw = client.post()
                    .uri("/models/{model}:generateContent", cfg.model())
                    .header("x-goog-api-key", cfg.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw mapHttpError(e);
        } catch (ResourceAccessException e) {
            throw new AiProviderException(name(), AiProviderException.Kind.TIMEOUT,
                    "Gemini no respondió a tiempo o no se pudo conectar. Inténtalo de nuevo.", e);
        }
        return parse(raw);
    }

    VisualAnalysis parse(String raw) {
        try {
            JsonNode root = mapper.readTree(raw);
            JsonNode blocked = root.path("promptFeedback").path("blockReason");
            if (!blocked.isMissingNode() && !blocked.isNull()) {
                throw new AiProviderException(name(), AiProviderException.Kind.BLOCKED,
                        "Gemini rechazó procesar las imágenes (" + blocked.asString() + ").");
            }
            StringBuilder text = new StringBuilder();
            for (JsonNode part : root.path("candidates").path(0).path("content").path("parts")) {
                if (part.has("text")) text.append(part.path("text").asString());
            }
            String json = JsonSupport.extractObject(text.toString());
            if (json == null) {
                throw new AiProviderException(name(), AiProviderException.Kind.INVALID_RESPONSE,
                        "Gemini devolvió una respuesta sin el formato esperado.");
            }
            return mapper.readValue(json, VisualAnalysis.class).withProvider(name() + " (" + cfg.model() + ")");
        } catch (AiProviderException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Respuesta de Gemini no interpretable: {}", e.getMessage());
            throw new AiProviderException(name(), AiProviderException.Kind.INVALID_RESPONSE,
                    "No se pudo interpretar la respuesta de Gemini.", e);
        }
    }

    private AiProviderException mapHttpError(RestClientResponseException e) {
        int code = e.getStatusCode().value();
        log.warn("Gemini HTTP {}: {}", code, e.getResponseBodyAsString().lines().findFirst().orElse(""));
        if (code == 400 && e.getResponseBodyAsString().contains("API_KEY")) {
            return new AiProviderException(name(), AiProviderException.Kind.AUTH,
                    "La clave de Gemini no es válida. Revisa GEMINI_API_KEY.", e);
        }
        if (code == 401 || code == 403) {
            return new AiProviderException(name(), AiProviderException.Kind.AUTH,
                    "Gemini rechazó la clave o el acceso al modelo " + cfg.model() + ".", e);
        }
        if (code == 404) {
            return new AiProviderException(name(), AiProviderException.Kind.HTTP_ERROR,
                    "El modelo de Gemini '" + cfg.model() + "' no existe o no está disponible. Revisa GEMINI_MODEL.", e);
        }
        if (code == 429) {
            return new AiProviderException(name(), AiProviderException.Kind.RATE_LIMITED,
                    "Se alcanzó el límite de uso de Gemini. Espera un momento y reintenta.", e);
        }
        return new AiProviderException(name(), AiProviderException.Kind.HTTP_ERROR,
                "Gemini respondió con un error (" + code + "). Reintenta en unos instantes.", e);
    }
}
