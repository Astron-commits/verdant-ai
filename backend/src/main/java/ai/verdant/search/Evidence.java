package ai.verdant.search;

/** Fragmento de información recuperado de una fuente, con su referencia. */
public record Evidence(String sourceCode, String sourceName, String title, String url, String snippet,
                       String query) {
}
