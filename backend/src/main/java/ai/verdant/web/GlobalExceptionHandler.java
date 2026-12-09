package ai.verdant.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import ai.verdant.ai.AiProviderException;
import ai.verdant.image.ImageValidationException;
import ai.verdant.service.AnalysisNotFoundException;
import ai.verdant.service.ReportNotReadyException;

/** Traduce los errores a respuestas JSON claras en español, sin filtrar detalles internos. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ImageValidationException.class)
    ResponseEntity<ApiError> images(ImageValidationException e) {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_IMAGE",
                "Algunas imágenes no se pudieron procesar.", e.getProblems(), false, null));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError> tooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(ApiError.of("FILE_TOO_LARGE",
                "Las imágenes superan el tamaño máximo permitido.", false));
    }

    @ExceptionHandler(MultipartException.class)
    ResponseEntity<ApiError> multipart(MultipartException e) {
        return ResponseEntity.badRequest().body(ApiError.of("INVALID_UPLOAD",
                "La carga de archivos no es válida. Vuelve a seleccionar las imágenes.", false));
    }

    @ExceptionHandler(AiProviderException.class)
    ResponseEntity<ApiError> ai(AiProviderException e) {
        HttpStatus status = switch (e.getKind()) {
            case NOT_CONFIGURED -> HttpStatus.SERVICE_UNAVAILABLE;
            case TIMEOUT -> HttpStatus.GATEWAY_TIMEOUT;
            case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            default -> HttpStatus.BAD_GATEWAY;
        };
        log.warn("Proveedor {} falló ({}): {}", e.getProvider(), e.getKind(), e.getMessage());
        return ResponseEntity.status(status).body(new ApiError("AI_" + e.getKind().name(), e.getMessage(),
                java.util.List.of(), e.isRetryable(), e.getProvider()));
    }

    @ExceptionHandler(AnalysisNotFoundException.class)
    ResponseEntity<ApiError> notFound(AnalysisNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("NOT_FOUND", e.getMessage(), false));
    }

    @ExceptionHandler(ReportNotReadyException.class)
    ResponseEntity<ApiError> notReady(ReportNotReadyException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiError.of("NOT_READY", e.getMessage(), false));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> noResource(NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("NOT_FOUND", "Recurso no encontrado.", false));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(ApiError.of("BAD_REQUEST", "Solicitud no válida.", false));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> other(Exception e) {
        log.error("Error inesperado", e);
        return ResponseEntity.internalServerError().body(ApiError.of("INTERNAL",
                "Ocurrió un error inesperado. Inténtalo de nuevo.", true));
    }
}
