package ai.verdant.search;

/** Resultado de consultar una fuente externa: si respondió y cuántos resultados aportó. */
public record SourceStatus(String sourceCode, String sourceName, boolean ok, int results, String message) {
}
