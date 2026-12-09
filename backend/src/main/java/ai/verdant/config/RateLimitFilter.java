package ai.verdant.config;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Límite de solicitudes por IP con ventana fija de un minuto, más un tope diario de
 * análisis nuevos por IP. Las rutas de análisis (que procesan imágenes y generan PDF)
 * tienen un límite más estricto que el resto de la API. La IP del cliente se obtiene
 * de request.getRemoteAddr(); detrás de un proxy (Render) se activa
 * server.forward-headers-strategy=framework para que refleje la IP real.
 */
@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {

    private final VerdantProperties props;
    private final Cache<String, AtomicInteger> counters = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1))
            .maximumSize(50_000)
            .build();
    private final Cache<String, AtomicInteger> daily = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(24))
            .maximumSize(50_000)
            .build();

    public RateLimitFilter(VerdantProperties props) {
        this.props = props;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean expensive = "POST".equals(request.getMethod()) && request.getRequestURI().startsWith("/api/analyses");
        int limit = expensive ? props.security().analysisRequestsPerMinute() : props.security().apiRequestsPerMinute();
        String key = (expensive ? "A:" : "G:") + request.getRemoteAddr();
        int count = counters.get(key, k -> new AtomicInteger()).incrementAndGet();
        if (count > limit) {
            reject(response, "60", "Has realizado demasiadas solicitudes. Espera un minuto e inténtalo de nuevo.");
            return;
        }
        boolean newAnalysis = "POST".equals(request.getMethod()) && "/api/analyses".equals(request.getRequestURI());
        if (newAnalysis) {
            int today = daily.get(request.getRemoteAddr(), k -> new AtomicInteger()).incrementAndGet();
            if (today > props.security().analysesPerDayPerIp()) {
                reject(response, "3600", "Has alcanzado el número máximo de análisis por día desde tu conexión. "
                        + "Vuelve a intentarlo mañana.");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response, String retryAfter, String message) throws IOException {
        response.setStatus(429);
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Retry-After", retryAfter);
        response.getWriter().write("{\"code\":\"RATE_LIMIT\",\"message\":\"" + message
                + "\",\"details\":[],\"retryable\":true}");
    }
}
