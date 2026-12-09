package ai.verdant.ai.model;

import java.util.List;

/**
 * Datos que se envían al motor de razonamiento. Solo incluye lo que aporta valor:
 * candidatos, síntomas observados, registros de la base local y evidencias externas.
 * Nunca incluye las imágenes ni datos del usuario.
 */
public record ReasoningRequest(
        Depth depth,
        List<VisualAnalysis.Candidate> candidates,
        List<VisualAnalysis.ObservedSymptom> symptoms,
        String visualHealthStatus,
        String visualSummary,
        List<KnowledgeRecord> knowledge,
        List<EvidenceItem> evidence) {

    public enum Depth { QUICK, COMPLETE }

    /** Registro de la base local candidato a explicar los síntomas. */
    public record KnowledgeRecord(String id, String kind, String name, String type, String causalAgent,
                                  String symptoms, String treatment, String prevention,
                                  List<String> matchedTerms, double matchScore) { }

    /** Fragmento de evidencia con identificador citables (S1, S2...). */
    public record EvidenceItem(String id, String source, String title, String url, String snippet) { }
}
