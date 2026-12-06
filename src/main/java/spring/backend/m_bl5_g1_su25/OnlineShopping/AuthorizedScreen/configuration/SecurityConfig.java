package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.configuration;

import jakarta.servlet.http.HttpSession;
import java.util.Map;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.GuestCartService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import lombok.extern.slf4j.Slf4j;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.security.SpringSessionBackedSessionRegistry;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.AuthRateLimitFilter;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.LoginAttemptService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.UserStatusRefreshFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final AuthRateLimitFilter authRateLimitFilter;
    private final LoginAttemptService loginAttemptService;
    private final UserStatusRefreshFilter userStatusRefreshFilter;
    private final GuestCartService guestCartService;
    private final CartItemService cartItemService;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * Spring Session (Redis, indexed repository) when it is on the classpath, so concurrent-session control
     * and forced expiry work across instances; otherwise the per-JVM registry.
     */
    @Bean
    public SessionRegistry sessionRegistry(
            ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepository) {
        FindByIndexNameSessionRepository<? extends Session> repository = sessionRepository.getIfAvailable();
        if (repository != null) {
            return new SpringSessionBackedSessionRegistry<>(repository);
        }
        return new SessionRegistryImpl();
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    /**
     * /actuator/**: only health is public; every other endpoint needs ROLE_ADMIN, either from an admin's
     * logged-in session (browser) or HTTP Basic with the dedicated scrape account
     * app.actuator.username/password (Prometheus), which exists in this chain only.
     * Application accounts are deliberately NOT accepted over HTTP Basic: that path has no rate limit and no
     * failed-login counter, so it would allow unlimited password guessing against real admin accounts.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain actuatorSecurityFilterChain(HttpSecurity http,
                                                           @Value("${app.actuator.username:}") String scrapeUsername,
                                                           @Value("${app.actuator.password:}") String scrapePassword)
            throws Exception {
        List<AuthenticationProvider> providers = new ArrayList<>();
        if (!scrapeUsername.isBlank() && !scrapePassword.isBlank()) {
            // Low BCrypt cost: verified on every scrape, and the secret is a long random env value.
            PasswordEncoder scrapeEncoder = new BCryptPasswordEncoder(4);
            DaoAuthenticationProvider scrapeAccount = new DaoAuthenticationProvider(new InMemoryUserDetailsManager(
                    User.withUsername(scrapeUsername)
                            .password(scrapeEncoder.encode(scrapePassword))
                            .roles("ADMIN")
                            .build()));
            scrapeAccount.setPasswordEncoder(scrapeEncoder);
            providers.add(scrapeAccount);
        } else {
            // No scrape account configured: HTTP Basic can never succeed, only session admins get in.
            providers.add(new AuthenticationProvider() {
                @Override
                public Authentication authenticate(Authentication authentication) {
                    throw new BadCredentialsException("HTTP Basic is disabled for actuator");
                }

                @Override
                public boolean supports(Class<?> authentication) {
                    return true;
                }
            });
        }

        http
            .securityMatcher(EndpointRequest.toAnyEndpoint())
            .authenticationManager(new ProviderManager(providers))
            .addFilterAfter(userStatusRefreshFilter, BasicAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(EndpointRequest.to(HealthEndpoint.class)).permitAll()
                .anyRequest().hasRole("ADMIN")
            )
            .httpBasic(Customizer.withDefaults())
            .formLogin(AbstractHttpConfigurer::disable);
        return http.build();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SessionRegistry sessionRegistry) throws Exception {
        http
            .addFilterBefore(authRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(userStatusRefreshFilter, UsernamePasswordAuthenticationFilter.class)
            .sessionManagement(session -> session
                .maximumSessions(5)
                .expiredUrl("/authority/signin?expired")
                .sessionRegistry(sessionRegistry)
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/",
                    "/guest",
                    "/guest/**",
                    "/product/list",
                    "/product/detailproduct/**",
                    "/cart/product/**",
                    "/cart/count",
                    // Visitors can build a cart; it is merged into theirs on sign-in. Checkout still needs login.
                    "/cart/cart-list",
                    "/cart/add",
                    "/cart/update",
                    "/cart/delete",
                    "/api/categories/**",
                    "/api/address/**",
                    "/authority/signin",
                    "/authority/signup",
                    "/authority/forgot-password",
                    "/authority/reset-password",
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    "/uploads/**",
                    "/favicon.ico",
                    "/error",
                    "/error/**"
                ).permitAll()
                .requestMatchers("/account-list", "/account-edit/**").hasRole("ADMIN")
                .requestMatchers(
                    "/staff/**",
                    "/product",
                    "/product/detail/**",
                    "/product/update/**",
                    "/product/import",
                    "/product/products/**",
                    "/product/api/**",
                    "/api/products/**",
                    "/suppliers/**",
                    "/api/suppliers/**",
                    "/inventory/**",
                    "/transactions/**",
                    "/customerService/reportViewForStaff",
                    "/customerService/*/respondFormForStaff",
                    "/customerService/*/respond"
                ).hasAnyRole("STAFF", "ADMIN")
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/authority/signin")
                .loginProcessingUrl("/authority/signin")
                .successHandler(authenticationSuccessHandler())
                .failureHandler(authenticationFailureHandler())
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/authority/logout")
                .logoutSuccessUrl("/authority/signin?logout")
                .invalidateHttpSession(true)
                .deleteCookies("SESSION", "JSESSIONID")
                .permitAll()
            )
            .exceptionHandling(ex -> ex
                .defaultAuthenticationEntryPointFor(
                    (request, response, authException) -> sendJsonError(response, HttpServletResponse.SC_UNAUTHORIZED, "Bạn cần đăng nhập để thực hiện thao tác này"),
                    this::isApiRequest
                )
                .defaultAuthenticationEntryPointFor(
                    new LoginUrlAuthenticationEntryPoint("/authority/signin"),
                    request -> !isApiRequest(request)
                )
                .accessDeniedHandler(accessDeniedHandler())
            );

        return http.build();
    }

    /** Never blocks sign-in: a failed merge leaves the visitor cart in the session and is only logged. */
    private void mergeGuestCart(HttpServletRequest request, Authentication authentication) {
        HttpSession session = request.getSession(false);
        if (session == null || !(authentication.getPrincipal() instanceof CustomUserDetails user)) {
            return;
        }
        Map<Integer, Integer> guestItems = guestCartService.items(session);
        if (guestItems.isEmpty()) {
            return;
        }
        try {
            cartItemService.mergeGuestCart(user.getUserId(), guestItems);
            guestCartService.clear(session);
        } catch (RuntimeException ex) {
            log.warn("Could not merge guest cart into the cart of user {}", user.getUserId(), ex);
        }
    }

    @Bean
    public AuthenticationSuccessHandler authenticationSuccessHandler() {
        HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
        return (HttpServletRequest request, HttpServletResponse response, Authentication authentication) -> {
            loginAttemptService.resetAttempts(authentication.getName());
            mergeGuestCart(request, authentication);
            SavedRequest savedRequest = requestCache.getRequest(request, response);
            if (savedRequest != null) {
                String targetUrl = savedRequest.getRedirectUrl();
                requestCache.removeRequest(request, response);
                response.sendRedirect(targetUrl);
                return;
            }
            for (GrantedAuthority authority : authentication.getAuthorities()) {
                String role = authority.getAuthority();
                if ("ROLE_ADMIN".equals(role)) {
                    response.sendRedirect("/account-list");
                    return;
                }
                if ("ROLE_STAFF".equals(role)) {
                    response.sendRedirect("/staff/staff-dashboard");
                    return;
                }
            }
            response.sendRedirect("/guest");
        };
    }

    @Bean
    public AuthenticationFailureHandler authenticationFailureHandler() {
        return (request, response, exception) -> {
            if (exception instanceof LockedException) {
                response.sendRedirect("/authority/signin?locked");
            } else if (exception instanceof DisabledException) {
                response.sendRedirect("/authority/signin?disabled");
            } else if (exception instanceof BadCredentialsException) {
                boolean locked = loginAttemptService.recordFailedAttempt(request.getParameter("username"));
                if (locked) {
                    response.sendRedirect("/authority/signin?locked");
                } else {
                    response.sendRedirect("/authority/signin?error");
                }
            } else {
                response.sendRedirect("/authority/signin?error");
            }
        };
    }

    @Bean
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) -> {
            if (isApiRequest(request)) {
                sendJsonError(response, HttpServletResponse.SC_FORBIDDEN, "Bạn không có quyền truy cập tài nguyên này");
                return;
            }
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            request.setAttribute("errorMessage", "Bạn không có quyền truy cập vào trang hoặc tài nguyên này.");
            request.getRequestDispatcher("/error/403").forward(request, response);
        };
    }

    private boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String accept = request.getHeader("Accept");
        return (uri != null && (uri.startsWith("/api/") || uri.startsWith("/product/api/")))
                || (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE)
                    && !accept.contains(MediaType.TEXT_HTML_VALUE));
    }

    private void sendJsonError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"status\":" + status + ",\"message\":\"" + message + "\"}");
    }
}
