package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final String SIGNIN_PATH = "/authority/signin";
    private static final String FORGOT_PASSWORD_PATH = "/authority/forgot-password";

    // Bounded and self-expiring so spoofed/rotating clients cannot grow memory without limit.
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(100_000)
            .expireAfterAccess(Duration.ofMinutes(10))
            .build();

    @Value("${app.security.rate-limit.signin-per-minute:10}")
    private int signinPerMinute;

    @Value("${app.security.rate-limit.forgot-password-per-minute:5}")
    private int forgotPasswordPerMinute;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = resolvePath(request);
        int capacity;
        if (SIGNIN_PATH.equals(path)) {
            capacity = signinPerMinute;
        } else if (FORGOT_PASSWORD_PATH.equals(path)) {
            capacity = forgotPasswordPerMinute;
        } else {
            filterChain.doFilter(request, response);
            return;
        }

        String bucketKey = resolveClientIp(request) + ":" + path;
        Bucket bucket = buckets.get(bucketKey, k -> createBucket(capacity));
        if (!bucket.tryConsume(1)) {
            response.setStatus(429);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            String accept = request.getHeader("Accept");
            if (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE)
                    && !accept.contains(MediaType.TEXT_HTML_VALUE)) {
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"status\":429,\"message\":\"Quá nhiều yêu cầu. Vui lòng thử lại sau ít phút.\"}");
            } else {
                response.setContentType("text/plain;charset=UTF-8");
                response.getWriter().write("Quá nhiều yêu cầu. Vui lòng thử lại sau ít phút.");
            }
            return;
        }

        filterChain.doFilter(request, response);
    }

    public void resetBuckets() {
        buckets.invalidateAll();
    }

    private Bucket createBucket(int capacity) {
        return Bucket.builder()
                .addLimit(limit -> limit.capacity(capacity).refillGreedy(capacity, Duration.ofMinutes(1)))
                .build();
    }

    private String resolvePath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        return (servletPath != null && !servletPath.isEmpty()) ? servletPath : request.getRequestURI();
    }

    /**
     * Uses the socket address only. X-Forwarded-For is client-controlled; behind a trusted
     * reverse proxy set server.forward-headers-strategy=native so Tomcat rewrites remoteAddr.
     */
    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr != null ? remoteAddr : "unknown";
    }
}
