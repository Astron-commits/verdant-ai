package ai.verdant.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Traduce DATABASE_URL (formato postgres://usuario:clave@host:puerto/base?sslmode=require),
 * el que entregan Neon, Render o Railway, a las propiedades JDBC de Spring.
 * Solo actúa si DATABASE_URL existe; en local se siguen usando DB_HOST, DB_USER, etc.
 */
public final class DatabaseUrl {

    private DatabaseUrl() { }

    public static Map<String, String> toSpringProperties(String databaseUrl) {
        Map<String, String> out = new LinkedHashMap<>();
        if (databaseUrl == null || databaseUrl.isBlank()) return out;
        String raw = databaseUrl.trim();
        if (raw.startsWith("jdbc:")) raw = raw.substring(5);
        URI uri = URI.create(raw);
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equals("postgres") || scheme.equals("postgresql"))) {
            throw new IllegalArgumentException("DATABASE_URL debe empezar por postgres:// o postgresql://");
        }
        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() > 0) jdbc.append(':').append(uri.getPort());
        jdbc.append(uri.getRawPath() == null || uri.getRawPath().isBlank() ? "/postgres" : uri.getRawPath());
        StringBuilder query = new StringBuilder();
        boolean hasSsl = false;
        if (uri.getRawQuery() != null) {
            for (String part : uri.getRawQuery().split("&")) {
                if (part.isBlank()) continue;
                String key = part.split("=", 2)[0];
                // El controlador JDBC de PostgreSQL no admite channel_binding como parámetro de URL de libpq.
                if (key.equals("channel_binding")) continue;
                if (key.equals("sslmode")) hasSsl = true;
                query.append(query.isEmpty() ? "" : "&").append(part);
            }
        }
        if (!hasSsl && !isLocal(uri.getHost())) query.append(query.isEmpty() ? "" : "&").append("sslmode=require");
        if (!query.isEmpty()) jdbc.append('?').append(query);
        out.put("spring.datasource.url", jdbc.toString());
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null) {
            String[] up = userInfo.split(":", 2);
            out.put("spring.datasource.username", decode(up[0]));
            if (up.length > 1) out.put("spring.datasource.password", decode(up[1]));
        }
        return out;
    }

    /** Aplica DATABASE_URL como propiedades del sistema (prioridad sobre application.yml). */
    public static void applyFromEnvironment() {
        String url = System.getenv("DATABASE_URL");
        if (url == null || url.isBlank() || System.getProperty("spring.datasource.url") != null) return;
        toSpringProperties(url).forEach(System::setProperty);
    }

    private static boolean isLocal(String host) {
        return host == null || host.equals("localhost") || host.equals("127.0.0.1") || host.equals("db")
                || host.equals("postgres");
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }
}
