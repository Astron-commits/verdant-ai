package ai.verdant.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Protege /api/admin/** con un token (cabecera X-Admin-Token). Si VERDANT_ADMIN_TOKEN
 * no está definido, las rutas de administración quedan deshabilitadas.
 */
@Component
@Order(2)
public class AdminTokenFilter extends OncePerRequestFilter {

    private final VerdantProperties props;

    public AdminTokenFilter(VerdantProperties props) {
        this.props = props;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/admin/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String expected = props.security().adminToken();
        String given = request.getHeader("X-Admin-Token");
        if (expected == null || expected.isBlank()) {
            reject(response, 403, "Las rutas de administración están deshabilitadas (define VERDANT_ADMIN_TOKEN).");
            return;
        }
        if (given == null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                given.getBytes(StandardCharsets.UTF_8))) {
            reject(response, 401, "Token de administración inválido.");
            return;
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":\"FORBIDDEN\",\"message\":\"" + message + "\",\"retryable\":false}");
    }
}
