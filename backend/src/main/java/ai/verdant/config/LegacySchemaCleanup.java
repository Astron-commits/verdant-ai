package ai.verdant.config;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Compatibilidad con bases creadas por la versión 1 (con Gemini): la columna
 * analyses.demo era obligatoria y ya no existe en el modelo. Se elimina la
 * restricción (PostgreSQL) o la columna (SQLite) para que los análisis nuevos se
 * puedan guardar. No se borra ningún dato de la base de conocimiento.
 */
@Component
@Order(0)
public class LegacySchemaCleanup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacySchemaCleanup.class);

    private final DataSource dataSource;

    public LegacySchemaCleanup(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (Connection c = dataSource.getConnection()) {
            if (!hasColumn(c.getMetaData(), "analyses", "demo")) return;
            String product = c.getMetaData().getDatabaseProductName().toLowerCase();
            try (Statement st = c.createStatement()) {
                if (product.contains("postgres")) {
                    st.execute("ALTER TABLE analyses ALTER COLUMN demo DROP NOT NULL");
                } else if (product.contains("sqlite")) {
                    st.execute("ALTER TABLE analyses DROP COLUMN demo");
                }
            }
            log.info("Esquema de la versión 1 adaptado: columna analyses.demo ya no es obligatoria.");
        } catch (Exception e) {
            log.warn("No se pudo adaptar el esquema heredado: {}", e.getMessage());
        }
    }

    private static boolean hasColumn(DatabaseMetaData md, String table, String column) throws Exception {
        for (String t : new String[]{table, table.toUpperCase()}) {
            try (ResultSet rs = md.getColumns(null, null, t, null)) {
                while (rs.next()) {
                    if (column.equalsIgnoreCase(rs.getString("COLUMN_NAME"))) return true;
                }
            }
        }
        return false;
    }
}
