package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserStatusRefreshFilterTest {

    private static final int USER_ID = 42;

    private final UserStatusService userStatusService = mock(UserStatusService.class);
    private final UserStatusRefreshFilter filter = new UserStatusRefreshFilter(userStatusService);

    @BeforeEach
    void authenticateCustomer() {
        CustomUserDetails principal = new CustomUserDetails(
                USER_ID, "alice", "alice@test.local", null, Role.CUSTOMER, UserStatus.ACTIVE, false, true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/css/site.css", "/js/app.js", "/images/logo.png", "/uploads/st25_rice.jpg",
            "/favicon.ico", "/actuator/health"})
    void staticResourcesNeverLookUpTheAccount(String path) throws Exception {
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", path), new MockHttpServletResponse(), chain);

        verifyNoInteractions(userStatusService);
        assertThat(chain.getRequest()).as("request continues down the chain").isNotNull();
    }

    @Test
    void pageRequestChecksAccountAndContinuesWhenActive() throws Exception {
        when(userStatusService.getStatus(USER_ID))
                .thenReturn(new UserStatusSnapshot(Role.CUSTOMER, UserStatus.ACTIVE, false, null));
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/order/order-list"), new MockHttpServletResponse(), chain);

        verify(userStatusService).getStatus(USER_ID);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void lockedAccountIsLoggedOutAndRedirected() throws Exception {
        when(userStatusService.getStatus(USER_ID)).thenReturn(new UserStatusSnapshot(
                Role.CUSTOMER, UserStatus.ACTIVE, false, LocalDateTime.now().plusMinutes(10)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/order/order-list"), response, chain);

        assertThat(response.getRedirectedUrl()).isEqualTo("/authority/signin?disabled");
        assertThat(chain.getRequest()).as("request stopped").isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void expiredTemporaryLockInCachedSnapshotDoesNotLogOut() throws Exception {
        when(userStatusService.getStatus(USER_ID)).thenReturn(new UserStatusSnapshot(
                Role.CUSTOMER, UserStatus.ACTIVE, false, LocalDateTime.now().minusMinutes(1)));
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/order/order-list"), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void changedRoleIsAppliedToTheCurrentAuthentication() throws Exception {
        when(userStatusService.getStatus(USER_ID))
                .thenReturn(new UserStatusSnapshot(Role.STAFF, UserStatus.ACTIVE, false, null));

        filter.doFilter(new MockHttpServletRequest("GET", "/guest"), new MockHttpServletResponse(), new MockFilterChain());

        CustomUserDetails refreshed = (CustomUserDetails) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
        assertThat(refreshed.getRole()).isEqualTo(Role.STAFF);
        assertThat(refreshed.getPassword()).isNull();
    }
}
