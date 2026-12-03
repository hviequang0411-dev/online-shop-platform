package spring.backend.m_bl5_g1_su25.OnlineShopping.common.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Gives every request a correlation id: reuses the caller's X-Request-Id (or X-Correlation-Id) when it
 * looks safe, otherwise generates one. The id is put in the MDC so every log line of the request carries
 * it, and echoed in the response header so clients and proxies can quote it.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String MDC_KEY = "correlationId";
    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    // Client-supplied ids end up in logs: accept only short, log-safe tokens.
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String correlationId = resolveCorrelationId(request);
        // Kept on the request so the error dispatch of the same request logs the same id.
        request.setAttribute(MDC_KEY, correlationId);
        MDC.put(MDC_KEY, correlationId);
        response.setHeader(REQUEST_ID_HEADER, correlationId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    private String resolveCorrelationId(HttpServletRequest request) {
        if (request.getAttribute(MDC_KEY) instanceof String existing) {
            return existing;
        }
        String candidate = request.getHeader(REQUEST_ID_HEADER);
        if (candidate == null || candidate.isBlank()) {
            candidate = request.getHeader(CORRELATION_ID_HEADER);
        }
        if (candidate != null && SAFE_ID.matcher(candidate).matches()) {
            return candidate;
        }
        return UUID.randomUUID().toString();
    }
}
