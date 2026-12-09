package ai.verdant.ai;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import ai.verdant.ai.model.ReasoningRequest;
import ai.verdant.ai.model.ReasoningResult;
import ai.verdant.config.HttpClientConfig.RestClientFactory;
import ai.verdant.config.VerdantProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Razonamiento con la API oficial de DeepSeek (formato compatible con OpenAI,
 * /chat/completions). Cambiando DEEPSEEK_BASE_URL y los modelos se puede usar
 * otro proveedor compatible sin tocar el código.
 */
@Component
public class DeepSeekReasoningEngine implements ReasoningEngine {

    private static final Logger log = LoggerFactory.getLogger(DeepSeekReasoningEngine.class);

    private final VerdantProperties.DeepSeek cfg;
    private final ObjectMapper mapper;
    private final RestClient quickClient;
    private final RestClient completeClient;

    public DeepSeekReasoningEngine(VerdantProperties props, ObjectMapper mapper, RestClientFactory factory) {
        this.cfg = props.ai().deepseek();
        this.mapper = mapper;
        this.quickClient = factory.create(cfg.baseUrl(), Duration.ofSeconds(cfg.timeoutSeconds()));
        this.completeClient = factory.create(cfg.baseUrl(), Duration.ofSeconds(cfg.completeTimeoutSeconds()));
    }

    @Override
    public String name() { return "DeepSeek"; }

    @Override
    public String model(ReasoningRequest.Depth depth) {
        return depth == ReasoningRequest.Depth.QUICK ? cfg.quickModel() : cfg.completeModel();
    }

    @Override
    public boolean isConfigured() { return cfg.configured(); }

    @Override
    public ReasoningResult reason(ReasoningRequest request) {
        if (!isConfigured()) {
            throw new AiProviderException(name(), AiProviderException.Kind.NOT_CONFIGURED,
                    "DeepSeek no está configurado: define DEEPSEEK_API_KEY en el archivo .env.");
        }
        boolean quick = request.depth() == ReasoningRequest.Depth.QUICK;
        String model = model(request.depth());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", List.of(
                Map.of("role", "system", "content", Prompts.REASONING_SYSTEM + "\n"
                        + (quick ? Prompts.quickDepthNote() : Prompts.completeDepthNote())),
                Map.of("role", "user", "content", "DATA (JSON):\n" + mapper.writeValueAsString(request))));
        body.put("response_format", Map.of("type", "json_object"));
        body.put("max_tokens", quick ? 1500 : 4000);
        // Informe rápido: sin modo de pensamiento extendido para priorizar la velocidad.
        if (quick) body.put("thinking", Map.of("type", "disabled"));
        String raw;
        try {
            raw = (quick ? quickClient : completeClient).post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + cfg.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw mapHttpError(e, model);
        } catch (ResourceAccessException e) {
            throw new AiProviderException(name(), AiProviderException.Kind.TIMEOUT,
                    "DeepSeek no respondió a tiempo. Puedes reintentar.", e);
        }
        return parse(raw, model);
    }

    ReasoningResult parse(String raw, String model) {
        try {
            JsonNode root = mapper.readTree(raw);
            String content = root.path("choices").path(0).path("message").path("content").asString("");
            String json = JsonSupport.extractObject(content);
            if (json == null) {
                throw new AiProviderException(name(), AiProviderException.Kind.INVALID_RESPONSE,
                        "DeepSeek devolvió una respuesta sin el formato esperado.");
            }
            return mapper.readValue(json, ReasoningResult.class).withProvider(name() + " (" + model + ")");
        } catch (AiProviderException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Respuesta de DeepSeek no interpretable: {}", e.getMessage());
            throw new AiProviderException(name(), AiProviderException.Kind.INVALID_RESPONSE,
                    "No se pudo interpretar la respuesta de DeepSeek.", e);
        }
    }

    private AiProviderException mapHttpError(RestClientResponseException e, String model) {
        int code = e.getStatusCode().value();
        log.warn("DeepSeek HTTP {}", code);
        return switch (code) {
            case 401, 403 -> new AiProviderException(name(), AiProviderException.Kind.AUTH,
                    "DeepSeek rechazó la clave. Revisa DEEPSEEK_API_KEY.", e);
            case 402 -> new AiProviderException(name(), AiProviderException.Kind.AUTH,
                    "La cuenta de DeepSeek no tiene saldo suficiente.", e);
            case 429 -> new AiProviderException(name(), AiProviderException.Kind.RATE_LIMITED,
                    "Se alcanzó el límite de uso de DeepSeek. Reintenta en unos instantes.", e);
            case 400, 404, 422 -> new AiProviderException(name(), AiProviderException.Kind.HTTP_ERROR,
                    "DeepSeek no aceptó la solicitud (¿modelo '" + model + "' válido?). Revisa la configuración.", e);
            default -> new AiProviderException(name(), AiProviderException.Kind.HTTP_ERROR,
                    "DeepSeek respondió con un error (" + code + "). Puedes reintentar.", e);
        };
    }
}
