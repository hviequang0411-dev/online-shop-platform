package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.service.EmailService;


import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Covers the Phase 1 review findings A (seed images) and D (reset link). Payment hardening (C) is now enforced by the VNPay IPN, see VnPayAndAutoCancelIntegrationTest. */
class ReviewFixesIntegrationTest extends AbstractIntegrationTest {

    @Autowired private EmailService emailService;

    @Test
    void seedProductImagesBundledInJarAreServed() throws Exception {
        mockMvc.perform(get("/uploads/sony_wh1000xm5.jpg"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/uploads/does_not_exist.jpg"))
                .andExpect(status().isNotFound());
    }

    @Test
    void passwordResetLinkUsesConfiguredBaseUrl() {
        assertEquals("https://shop.test.local/authority/reset-password?token=abc-123",
                emailService.buildPasswordResetLink("abc-123"));
    }

    @Test
    void manualMarkAsPaidEndpointNoLongerExists() throws Exception {
        // Orders become PAID only through the signed VNPay IPN; staff/admin cannot mark them paid by hand.
        var admin = createAdminUser("no_manual_pay", "Secret@123");
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/transactions/create")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(
                                spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails.from(admin)))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("orderId", "1"))
                .andExpect(status().is4xxClientError());
    }
}
