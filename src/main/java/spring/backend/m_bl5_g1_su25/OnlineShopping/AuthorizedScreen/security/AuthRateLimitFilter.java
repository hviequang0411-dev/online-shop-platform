package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.ratelimit.RateLimitBucketStore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Limits POST /authority/signin, /authority/forgot-password and /authority/resend-verification per client IP. */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final String SIGNIN_PATH = "/authority/signin";
    private static final String FORGOT_PASSWORD_PATH = "/authority/forgot-password";
    private static final String RESEND_VERIFICATION_PATH = "/authority/resend-verification";

    private final RateLimitBucketStore bucketStore;

    @Value("${app.security.rate-limit.signin-per-minute:10}")
    private int signinPerMinute;

    @Value("${app.security.rate-limit.forgot-password-per-minute:5}")
    private int forgotPasswordPerMinute;

    @Value("${app.security.rate-limit.resend-verification-per-minute:5}")
    private int resendVerificationPerMinute;

    public AuthRateLimitFilter(RateLimitBucketStore bucketStore) {
        this.bucketStore = bucketStore;
    }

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
        } else if (RESEND_VERIFICATION_PATH.equals(path)) {
            capacity = resendVerificationPerMinute;
        } else {
            filterChain.doFilter(request, response);
            return;
        }

        String bucketKey = resolveClientIp(request) + ":" + path;
        if (!bucketStore.tryConsume(bucketKey, capacity)) {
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
        bucketStore.reset();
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
