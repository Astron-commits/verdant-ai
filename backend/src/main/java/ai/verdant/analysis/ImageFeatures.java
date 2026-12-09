package ai.verdant.analysis;

import java.util.List;

/**
 * Rasgos calculados localmente a partir de una fotografía (color, nitidez, luz).
 * Son medidas objetivas de píxeles: NO identifican especies ni diagnostican.
 *
 * @param vegetationPct porcentaje de la imagen con tonos de vegetación (verdes y amarillos)
 * @param yellowPct     porcentaje del tejido vegetal con tonos amarillos
 * @param lesionPct     porcentaje del tejido vegetal con zonas marrones u oscuras rodeadas de verde
 * @param whitishPct    porcentaje del tejido vegetal con zonas blanquecinas rodeadas de verde
 * @param spotCount     número de manchas oscuras aisladas sobre tejido verde
 * @param brightness    luminosidad media (0-100)
 * @param sharpness     nitidez (varianza del laplaciano; valores bajos indican desenfoque)
 */
public record ImageFeatures(int slot, String role, int width, int height, double vegetationPct, double yellowPct,
                            double lesionPct, double whitishPct, int spotCount, double brightness,
                            double sharpness, List<String> qualityIssues, List<Indicator> indicators,
                            boolean usable) {

    /** Indicio visual que conviene comprobar; incluye los síntomas del catálogo relacionados. */
    public record Indicator(String code, String label, String detail, List<String> relatedSymptoms) { }
}
