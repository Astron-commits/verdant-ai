package ai.verdant.service.model;

/**
 * Referencia mostrada al usuario.
 * kind: API (consultada en tiempo real en este análisis), BASE_LOCAL (registro de la
 * base VERDANT con su referencia registrada) o VERIFICAR (enlace para contrastar).
 */
public record SourceRef(String name, String url, String kind, String note) {
}
