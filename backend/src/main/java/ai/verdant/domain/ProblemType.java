package ai.verdant.domain;

/** Categorías de problemas de salud vegetal que el sistema distingue. */
public enum ProblemType {
    HONGO("Enfermedad causada por hongos u oomicetos", "Hongo / oomiceto"),
    BACTERIA("Enfermedad bacteriana", "Bacteria"),
    VIRUS("Enfermedad viral", "Virus"),
    PLAGA("Plaga", "Plaga"),
    DEFICIENCIA_NUTRICIONAL("Deficiencia nutricional", "Nutrición"),
    ESTRES_AMBIENTAL("Estrés ambiental", "Ambiental"),
    RIEGO("Problema de riego", "Riego"),
    DANO_FISICO("Daño físico", "Daño físico"),
    DESCONOCIDO("Origen no determinado", "Indeterminado");

    private final String label;
    private final String shortLabel;

    ProblemType(String label, String shortLabel) {
        this.label = label;
        this.shortLabel = shortLabel;
    }

    public String label() {
        return label;
    }

    public String shortLabel() {
        return shortLabel;
    }

    public static ProblemType parse(String value) {
        if (value == null) return DESCONOCIDO;
        String v = value.trim().toUpperCase();
        switch (v) {
            case "FUNGAL", "FUNGUS", "OOMYCETE", "HONGO" -> { return HONGO; }
            case "BACTERIAL", "BACTERIA" -> { return BACTERIA; }
            case "VIRAL", "VIRUS" -> { return VIRUS; }
            case "PEST", "PLAGA", "INSECT" -> { return PLAGA; }
            case "NUTRITIONAL", "NUTRIENT", "DEFICIENCIA_NUTRICIONAL" -> { return DEFICIENCIA_NUTRICIONAL; }
            case "ENVIRONMENTAL", "ESTRES_AMBIENTAL" -> { return ESTRES_AMBIENTAL; }
            case "WATERING", "WATER", "RIEGO" -> { return RIEGO; }
            case "PHYSICAL", "MECHANICAL", "DANO_FISICO" -> { return DANO_FISICO; }
            default -> { return DESCONOCIDO; }
        }
    }
}
