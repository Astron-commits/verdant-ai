package ai.verdant.service.model;

/**
 * Referencia mostrada al usuario.
 * kind: API (consultada en tiempo real en este análisis), BASE_LOCAL (registro de la
 * base VERDANT con su referencia registrada), VERIFICAR (enlace para contrastar) o MODELO (modelo de
 * reconocimiento visual usado en el análisis).
 */
public record SourceRef(String name, String url, String kind, String note) {
}
