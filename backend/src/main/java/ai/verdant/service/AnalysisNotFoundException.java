package ai.verdant.service;

public class AnalysisNotFoundException extends RuntimeException {
    public AnalysisNotFoundException(String id) {
        super("No existe el análisis solicitado o ha caducado.");
    }
}
