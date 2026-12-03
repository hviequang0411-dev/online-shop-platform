package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.AuthRateLimitFilter;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Supplier;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.SupplierStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.SupplierRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SecurityAccessControlIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AuthRateLimitFilter authRateLimitFilter;

    @Autowired
    private SupplierRepository supplierRepository;

    @BeforeEach
    void resetRateLimits() {
        authRateLimitFilter.resetBuckets();
    }

    @Test
    void anonymousUsersAreRedirectedFromProtectedPagesAndBlockedFromApis() throws Exception {
        for (String url : List.of("/account-list", "/staff/orders", "/product", "/suppliers", "/inventory", "/transactions")) {
            mockMvc.perform(get(url))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/authority/signin"));
        }

        Product product = createProduct("API Security Item", new BigDecimal("100000.00"), 5);
        mockMvc.perform(get("/product/api/products/" + product.getProduct_id())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rbacEnforcesCustomerStaffAndAdminBoundaries() throws Exception {
        User customer = createCustomerUser("cust_rbac", "Secret@123");
        User staff = createStaffUser("staff_rbac", "Secret@123");
        User admin = createAdminUser("admin_rbac", "Secret@123");

        for (String staffOrAdminUrl : List.of("/account-list", "/staff/orders", "/suppliers", "/transactions")) {
            mockMvc.perform(get(staffOrAdminUrl).with(user(CustomUserDetails.from(customer))))
                    .andExpect(status().isForbidden());
        }

        // Customer cannot escalate privilege to STAFF via POST /account-edit/{id}
        mockMvc.perform(post("/account-edit/" + customer.getUser_id())
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("role", "STAFF")
                        .param("status", "ACTIVE"))
                .andExpect(status().isForbidden());
        assertEquals(Role.CUSTOMER, userRepository.findById(customer.getUser_id()).orElseThrow().getRole());

        // Staff accesses staff endpoints but is forbidden from /account-list
        mockMvc.perform(get("/staff/orders").with(user(CustomUserDetails.from(staff))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/suppliers").with(user(CustomUserDetails.from(staff))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/account-list").with(user(CustomUserDetails.from(staff))))
                .andExpect(status().isForbidden());

        // Admin accesses /account-list
        mockMvc.perform(get("/account-list").with(user(CustomUserDetails.from(admin))))
                .andExpect(status().isOk());
    }

    @Test
    void csrfAndPostRequiredForSupplierDeletion() throws Exception {
        User staff = createStaffUser("staff_csrf", "Secret@123");
        Supplier supplier = supplierRepository.save(Supplier.builder()
                .name("Test Supplier To Delete")
                .email("supplier@test.local")
                .phone("0909123123")
                .status(SupplierStatus.ACTIVE)
                .build());

        // Missing CSRF on POST must be rejected with 403
        mockMvc.perform(post("/suppliers/delete/" + supplier.getSupplier_id())
                        .with(user(CustomUserDetails.from(staff))))
                .andExpect(status().isForbidden());
        assertTrue(supplierRepository.findById(supplier.getSupplier_id()).isPresent());

        // GET delete must not delete the supplier
        mockMvc.perform(get("/suppliers/delete/" + supplier.getSupplier_id())
                        .with(user(CustomUserDetails.from(staff))))
                .andExpect(status().is4xxClientError());
        assertTrue(supplierRepository.findById(supplier.getSupplier_id()).isPresent());

        // POST with CSRF deletes supplier
        mockMvc.perform(post("/suppliers/delete/" + supplier.getSupplier_id())
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/suppliers"));
        assertTrue(supplierRepository.findById(supplier.getSupplier_id()).isEmpty());
    }

    @Test
    void forgotPasswordPreventsEmailEnumerationAndEnforcesRateLimit() throws Exception {
        User existing = createCustomerUser("forgot_user", "Secret@123");

        MvcResult existingResult = mockMvc.perform(post("/authority/forgot-password")
                        .with(csrf())
                        .with(fromIp("10.10.0.1"))
                        .param("email", existing.getEmail()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authority/signin"))
                .andReturn();

        MvcResult unknownResult = mockMvc.perform(post("/authority/forgot-password")
                        .with(csrf())
                        .with(fromIp("10.10.0.2"))
                        .param("email", "nonexistent_nobody@test.local"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authority/signin"))
                .andReturn();

        assertEquals(
                existingResult.getFlashMap().get("successMessage"),
                unknownResult.getFlashMap().get("successMessage")
        );

        // 5 allowed requests per minute for IP 10.10.0.50; 6th returns 429
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/authority/forgot-password")
                            .with(csrf())
                            .with(fromIp("10.10.0.50"))
                            .param("email", existing.getEmail()))
                    .andExpect(status().is3xxRedirection());
        }
        mockMvc.perform(post("/authority/forgot-password")
                        .with(csrf())
                        .with(fromIp("10.10.0.50"))
                        .param("email", existing.getEmail()))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void bruteForceLoginLockoutLocksAfterMaxFailedAttempts() throws Exception {
        User customer = createCustomerUser("lockout_user", "Correct@123");

        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(post("/authority/signin")
                            .with(csrf())
                            .with(fromIp("10.20.0.1"))
                            .param("username", customer.getUsername())
                            .param("password", "WrongPass"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/authority/signin?error"));
        }

        // 5th wrong attempt triggers account lock
        mockMvc.perform(post("/authority/signin")
                        .with(csrf())
                        .with(fromIp("10.20.0.1"))
                        .param("username", customer.getUsername())
                        .param("password", "WrongPass"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authority/signin?locked"));

        // Even with correct password, user remains locked
        mockMvc.perform(post("/authority/signin")
                        .with(csrf())
                        .with(fromIp("10.20.0.1"))
                        .param("username", customer.getUsername())
                        .param("password", "Correct@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authority/signin?locked"));
    }

    @Test
    void lockingUserOrChangingRoleInvalidatesActiveSessionImmediately() throws Exception {
        User customer = createCustomerUser("sess_cust", "Secret@123");
        User admin = createAdminUser("sess_admin", "Secret@123");

        // Customer logs in
        MvcResult loginResult = mockMvc.perform(post("/authority/signin")
                        .with(csrf())
                        .with(fromIp("10.30.0.1"))
                        .param("username", customer.getUsername())
                        .param("password", "Secret@123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession customerSession = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertNotNull(customerSession);

        mockMvc.perform(get("/order/order-list").session(customerSession))
                .andExpect(status().isOk());

        // Admin disables customer account
        mockMvc.perform(post("/account-edit/" + customer.getUser_id())
                        .with(user(CustomUserDetails.from(admin)))
                        .with(csrf())
                        .param("role", "CUSTOMER")
                        .param("status", "INACTIVE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/account-list"));

        // Customer's existing session is immediately rejected
        MvcResult blockedResult = mockMvc.perform(get("/order/order-list").session(customerSession))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String redirected = blockedResult.getResponse().getRedirectedUrl();
        assertNotNull(redirected);
        assertTrue(redirected.startsWith("/authority/signin?"));

        // Role demotion: Staff logs in, then Admin demotes Staff -> Customer
        User staff = createStaffUser("sess_staff", "Secret@123");
        MvcResult staffLogin = mockMvc.perform(post("/authority/signin")
                        .with(csrf())
                        .with(fromIp("10.30.0.2"))
                        .param("username", staff.getUsername())
                        .param("password", "Secret@123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession staffSession = (MockHttpSession) staffLogin.getRequest().getSession(false);
        assertNotNull(staffSession);

        mockMvc.perform(get("/suppliers").session(staffSession))
                .andExpect(status().isOk());

        mockMvc.perform(post("/account-edit/" + staff.getUser_id())
                        .with(user(CustomUserDetails.from(admin)))
                        .with(csrf())
                        .param("role", "CUSTOMER")
                        .param("status", "ACTIVE"))
                .andExpect(status().is3xxRedirection());

        MvcResult afterDemotion = mockMvc.perform(get("/suppliers").session(staffSession))
                .andReturn();
        int statusAfter = afterDemotion.getResponse().getStatus();
        assertTrue(statusAfter == 302 || statusAfter == 403,
                "Expected demoted staff session to be expired (302) or forbidden (403), got " + statusAfter);
    }

    private static RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    @Test
    void rateLimitCannotBeBypassedBySpoofingXForwardedFor() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/authority/forgot-password")
                            .with(csrf())
                            .with(fromIp("10.20.0.1"))
                            .header("X-Forwarded-For", "203.0.113." + i)
                            .param("email", "spoof_" + i + "@test.local"))
                    .andExpect(status().is3xxRedirection());
        }
        mockMvc.perform(post("/authority/forgot-password")
                        .with(csrf())
                        .with(fromIp("10.20.0.1"))
                        .header("X-Forwarded-For", "203.0.113.99")
                        .param("email", "spoof_last@test.local"))
                .andExpect(status().isTooManyRequests());
    }
}
