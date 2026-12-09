package ai.verdant.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import ai.verdant.vision.VisionUnavailableException;
import ai.verdant.service.ServiceBusyException;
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

    @ExceptionHandler(ServiceBusyException.class)
    ResponseEntity<ApiError> busy(ServiceBusyException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("Retry-After", "20")
                .body(ApiError.of("BUSY", e.getMessage(), true));
    }

    @ExceptionHandler(VisionUnavailableException.class)
    ResponseEntity<ApiError> models(VisionUnavailableException e) {
        log.warn("Modelos de reconocimiento no disponibles: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ApiError.of("MODELS_UNAVAILABLE",
                "Los modelos de reconocimiento visual no están disponibles en este servidor. "
                        + "El administrador debe instalarlos con scripts/download-models.sh.", true));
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

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError> method(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(ApiError.of("METHOD_NOT_ALLOWED",
                "Operación no permitida.", false));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError> mediaType(HttpMediaTypeNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(ApiError.of("UNSUPPORTED_MEDIA_TYPE",
                "Tipo de contenido no admitido.", false));
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> missing(Exception e) {
        return ResponseEntity.badRequest().body(ApiError.of("BAD_REQUEST",
                "Faltan datos en la solicitud. Sube al menos una fotografía.", false));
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
