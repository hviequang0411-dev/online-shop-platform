package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Only /actuator/health is public; every other actuator endpoint requires ROLE_ADMIN. */
class ActuatorSecurityIntegrationTest extends AbstractIntegrationTest {

    @Test
    void healthIsPublicWithoutDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator", "/actuator/info", "/actuator/metrics", "/actuator/metrics/jvm.memory.used",
            "/actuator/prometheus"})
    void anonymousIsRejected(String endpoint) throws Exception {
        mockMvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/info", "/actuator/metrics", "/actuator/prometheus"})
    void customerAndStaffAreForbidden(String endpoint) throws Exception {
        User customer = createCustomerUser("act_cust", "Secret@123");
        User staff = createStaffUser("act_staff", "Secret@123");

        mockMvc.perform(get(endpoint).with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(endpoint).with(user(CustomUserDetails.from(staff))))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotUseHttpBasicEither() throws Exception {
        User customer = createCustomerUser("act_basic_cust", "Secret@123");

        mockMvc.perform(get("/actuator/prometheus").with(httpBasic(customer.getUsername(), "Secret@123")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void applicationAdminAccountIsNotAcceptedOverHttpBasic() throws Exception {
        // HTTP Basic has no rate limit or lockout, so it must not become a password-guessing oracle for admins.
        User admin = createAdminUser("act_basic_admin", "Secret@123");

        mockMvc.perform(get("/actuator/prometheus").with(httpBasic(admin.getUsername(), "Secret@123")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminSeesMetricsAndHealthDetails() throws Exception {
        User admin = createAdminUser("act_admin", "Secret@123");

        mockMvc.perform(get("/actuator/prometheus").with(user(CustomUserDetails.from(admin))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("shop_orders_placed_total")));
        mockMvc.perform(get("/actuator/metrics").with(user(CustomUserDetails.from(admin))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health").with(user(CustomUserDetails.from(admin))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.redis.status").value("UP"));
    }

    @Test
    void adminLoggedInThroughFormCanOpenActuatorInBrowser() throws Exception {
        User admin = createAdminUser("act_form_admin", "Secret@123");
        var session = loginAndGetSessionCookie(admin.getUsername(), "Secret@123", "10.70.0.1");

        mockMvc.perform(get("/actuator/metrics").cookie(session))
                .andExpect(status().isOk());
    }

    @Test
    void prometheusScrapeAccountUsesHttpBasic() throws Exception {
        mockMvc.perform(get("/actuator/prometheus").with(httpBasic("scraper-test", "scraper-test-password")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")));
        mockMvc.perform(get("/actuator/prometheus").with(httpBasic("scraper-test", "wrong-password")))
                .andExpect(status().isUnauthorized());
    }
}
