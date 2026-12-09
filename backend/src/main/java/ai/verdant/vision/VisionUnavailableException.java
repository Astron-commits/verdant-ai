package ai.verdant.vision;

/** Los modelos de reconocimiento no están instalados o no se pudieron cargar. Nunca se sustituyen por datos simulados. */
public class VisionUnavailableException extends RuntimeException {

    public VisionUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
