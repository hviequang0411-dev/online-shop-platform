package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Re-checks the account of the logged-in user on each page/API request: a locked, disabled or deleted
 * account loses its session, and a changed role takes effect immediately. Static resources are skipped
 * and the status comes from a short-lived cache (UserStatusService) instead of one query per request.
 */
@Component
@RequiredArgsConstructor
public class UserStatusRefreshFilter extends OncePerRequestFilter {

    private static final List<String> SKIPPED_PREFIXES = List.of(
            "/css/", "/js/", "/images/", "/uploads/", "/webjars/", "/actuator/health");
    private static final List<String> SKIPPED_PATHS = List.of("/favicon.ico");

    private final UserStatusService userStatusService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return SKIPPED_PATHS.contains(path) || SKIPPED_PREFIXES.stream().anyMatch(path::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof CustomUserDetails details)) {
            filterChain.doFilter(request, response);
            return;
        }

        UserStatusSnapshot status = userStatusService.getStatus(details.getUserId());
        if (status == null || !status.canUseSession(LocalDateTime.now())) {
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            if (isApiRequest(request)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"status\":401,\"message\":\"Tài khoản đã bị khóa hoặc vô hiệu hóa\"}");
            } else {
                response.sendRedirect("/authority/signin?disabled");
            }
            return;
        }

        if (status.role() != details.getRole()) {
            CustomUserDetails refreshed = new CustomUserDetails(
                    details.getUserId(),
                    details.getUsername(),
                    details.getEmail(),
                    null,
                    status.role(),
                    status.status(),
                    status.deleted(),
                    true
            );
            UsernamePasswordAuthenticationToken refreshedAuth = new UsernamePasswordAuthenticationToken(
                    refreshed,
                    null,
                    refreshed.getAuthorities()
            );
            refreshedAuth.setDetails(authentication.getDetails());
            SecurityContext context = SecurityContextHolder.getContext();
            context.setAuthentication(refreshedAuth);
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String accept = request.getHeader("Accept");
        return (uri != null && (uri.startsWith("/api/") || uri.startsWith("/product/api/")))
                || (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE)
                && !accept.contains(MediaType.TEXT_HTML_VALUE));
    }
}
