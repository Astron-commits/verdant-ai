package ai.verdant.ai;

/** Error de un proveedor de IA, con indicación de si tiene sentido reintentar. */
public class AiProviderException extends RuntimeException {

    public enum Kind { NOT_CONFIGURED, TIMEOUT, AUTH, RATE_LIMITED, HTTP_ERROR, INVALID_RESPONSE, BLOCKED }

    private final String provider;
    private final Kind kind;

    public AiProviderException(String provider, Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.provider = provider;
        this.kind = kind;
    }

    public AiProviderException(String provider, Kind kind, String message) {
        this(provider, kind, message, null);
    }

    public String getProvider() { return provider; }
    public Kind getKind() { return kind; }

    public boolean isRetryable() {
        return kind == Kind.TIMEOUT || kind == Kind.RATE_LIMITED || kind == Kind.HTTP_ERROR
                || kind == Kind.INVALID_RESPONSE;
    }
}
