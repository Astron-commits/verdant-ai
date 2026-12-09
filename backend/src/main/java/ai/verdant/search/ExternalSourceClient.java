package ai.verdant.search;

import java.util.List;

/**
 * Conector a una fuente especializada mediante su API pública. Para añadir una
 * fuente nueva basta con implementar esta interfaz y anotarla con @Component.
 */
public interface ExternalSourceClient {
    String code();
    String displayName();
    boolean enabled();
    /** Busca información sobre un nombre científico (planta o agente causal). */
    List<Evidence> lookup(String scientificName);
}
