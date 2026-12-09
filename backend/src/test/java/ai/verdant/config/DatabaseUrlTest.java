package ai.verdant.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

class DatabaseUrlTest {

    @Test
    void urlDeNeonSeTraduceAJdbc() {
        Map<String, String> p = DatabaseUrl.toSpringProperties(
                "postgresql://verdant_owner:p%40ss%3Aw0rd@ep-cool-name-123456.us-east-2.aws.neon.tech/verdant?sslmode=require&channel_binding=require");
        assertThat(p.get("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://ep-cool-name-123456.us-east-2.aws.neon.tech/verdant?sslmode=require");
        assertThat(p.get("spring.datasource.username")).isEqualTo("verdant_owner");
        assertThat(p.get("spring.datasource.password")).isEqualTo("p@ss:w0rd");
    }

    @Test
    void urlSinSslEnHostRemotoExigeSsl() {
        Map<String, String> p = DatabaseUrl.toSpringProperties("postgres://u:p@db.example.com:6543/app");
        assertThat(p.get("spring.datasource.url")).isEqualTo("jdbc:postgresql://db.example.com:6543/app?sslmode=require");
    }

    @Test
    void urlLocalNoAnadeSsl() {
        Map<String, String> p = DatabaseUrl.toSpringProperties("postgres://verdant:verdant@localhost:5432/verdant");
        assertThat(p.get("spring.datasource.url")).isEqualTo("jdbc:postgresql://localhost:5432/verdant");
    }

    @Test
    void esquemaInvalidoSeRechaza() {
        assertThatThrownBy(() -> DatabaseUrl.toSpringProperties("mysql://u:p@h/db"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
