package ai.verdant.knowledge;

import java.util.ArrayList;
import java.util.List;

/** Resumen de una importación: creados, actualizados, omitidos (duplicados) y errores. */
public class ImportReport {
    public int created;
    public int updated;
    public int skippedDuplicates;
    /** Registros existentes a los que solo se añadieron campos que estaban vacíos (sin sobrescribir nada). */
    public int completed;
    public final List<String> errors = new ArrayList<>();
    public final List<String> warnings = new ArrayList<>();

    public void merge(ImportReport o) {
        created += o.created;
        updated += o.updated;
        skippedDuplicates += o.skippedDuplicates;
        completed += o.completed;
        errors.addAll(o.errors);
        warnings.addAll(o.warnings);
    }
}
