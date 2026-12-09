package ai.verdant.service;

/** El servidor alcanzó su límite de análisis simultáneos o diarios. */
public class ServiceBusyException extends RuntimeException {
    public ServiceBusyException(String message) {
        super(message);
    }
}
