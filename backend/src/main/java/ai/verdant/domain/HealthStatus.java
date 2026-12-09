package ai.verdant.domain;

public enum HealthStatus {
    BUENA("Salud aparentemente buena"),
    ESTRES("Posibles señales de estrés"),
    ATENCION("Síntomas que requieren atención"),
    INDETERMINADO("Estado indeterminado por falta de información");

    private final String label;

    HealthStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static HealthStatus parse(String value) {
        if (value == null) return INDETERMINADO;
        return switch (value.trim().toUpperCase()) {
            case "GOOD", "BUENA", "HEALTHY" -> BUENA;
            case "STRESS", "ESTRES" -> ESTRES;
            case "ATTENTION", "ATENCION", "DISEASED" -> ATENCION;
            default -> INDETERMINADO;
        };
    }
}
