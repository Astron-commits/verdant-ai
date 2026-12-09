package ai.verdant.service;

import java.util.List;

import ai.verdant.ai.model.VisualAnalysis;

/**
 * Observación visual de ejemplo para el MODO DEMOSTRACIÓN (VERDANT_DEMO_MODE=true).
 * Sustituye únicamente el paso de Gemini para poder recorrer la aplicación sin
 * claves; el resto del flujo (base local, búsqueda, razonamiento, PDF) es real.
 * La interfaz y el PDF lo indican siempre de forma visible.
 */
final class DemoVision {

    private DemoVision() { }

    static VisualAnalysis sample() {
        return new VisualAnalysis(
                true,
                new VisualAnalysis.ImageQuality(true, List.of(), List.of()),
                List.of(
                        new VisualAnalysis.Candidate("Tomate", "Solanum lycopersicum", "Solanaceae", "Solanum", 0.86,
                                List.of("Hojas compuestas imparipinnadas con folíolos dentados",
                                        "Tallos con pelos glandulares", "Frutos carnosos verdes en racimo")),
                        new VisualAnalysis.Candidate("Papa", "Solanum tuberosum", "Solanaceae", "Solanum", 0.09,
                                List.of("Hojas compuestas similares", "Sin frutos carnosos visibles"))),
                "El tomate y la papa comparten hojas compuestas; los racimos de frutos carnosos y el olor/glandulosidad "
                        + "de los tallos orientan a tomate.",
                new VisualAnalysis.Morphology(
                        "Hojas compuestas, folíolos ovados con borde dentado; hojas inferiores con lesiones.",
                        "Frutos verdes redondeados en racimo; sin lesiones visibles en frutos.",
                        "Planta herbácea erguida, tutorada."),
                List.of(
                        new VisualAnalysis.ObservedSymptom(
                                "Manchas marrones circulares con anillos concéntricos y halo amarillo",
                                "Hojas inferiores (más viejas)", "FUNGAL", "moderada", 3),
                        new VisualAnalysis.ObservedSymptom(
                                "Amarillamiento alrededor de las lesiones y en algunas hojas basales",
                                "Hojas inferiores", "UNKNOWN", "leve", 2)),
                new VisualAnalysis.HealthAssessment("ATTENTION",
                        "Lesiones foliares en hojas basales que avanzan hacia arriba.", 0.7),
                "Planta de tomate con lesiones necróticas concéntricas en hojas viejas.",
                "Demostración (sin Gemini)");
    }
}
