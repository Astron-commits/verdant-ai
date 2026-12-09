package ai.verdant.web;

import java.io.File;

import org.springframework.test.context.DynamicPropertyRegistry;

/** Las pruebas usan SQLite en un archivo temporal (también valida la alternativa a PostgreSQL). */
public final class TestDb {
    private TestDb() { }

    public static void sqlite(DynamicPropertyRegistry r, String name) {
        File f = new File("target/test-" + name + ".db");
        f.delete();
        r.add("spring.profiles.active", () -> "sqlite");
        r.add("spring.datasource.url", () -> "jdbc:sqlite:" + f.getPath());
        r.add("spring.datasource.driver-class-name", () -> "org.sqlite.JDBC");
        r.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        r.add("spring.jpa.database-platform", () -> "org.hibernate.community.dialect.SQLiteDialect");
    }
}
