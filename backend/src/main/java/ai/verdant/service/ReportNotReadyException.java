package ai.verdant.service;

public class ReportNotReadyException extends RuntimeException {
    public ReportNotReadyException(String message) {
        super(message);
    }
}
