package spring.backend.m_bl5_g1_su25.OnlineShopping;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheNames;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The per-request account check is served from the userStatus cache and evicted when an admin acts. */
class UserStatusCacheIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CacheManager cacheManager;

    @Test
    void statusIsCachedForPagesSkippedForStaticFilesAndEvictedWhenAdminLocksAccount() throws Exception {
        User customer = createCustomerUser("status_cache", "Secret@123");
        User admin = createAdminUser("status_admin", "Secret@123");
        Cache userStatus = cacheManager.getCache(CacheNames.USER_STATUS);
        assertThat(userStatus).isNotNull();
        Cookie session = loginAndGetSessionCookie(customer.getUsername(), "Secret@123", "10.50.0.1");
        userStatus.evict(customer.getUser_id());

        mockMvc.perform(get("/uploads/st25_rice.jpg").cookie(session)).andExpect(status().isOk());
        assertThat(userStatus.get(customer.getUser_id())).as("static files do not load the account").isNull();

        mockMvc.perform(get("/order/order-list").cookie(session)).andExpect(status().isOk());
        assertThat(userStatus.get(customer.getUser_id())).as("page request cached the status").isNotNull();

        mockMvc.perform(post("/account-edit/" + customer.getUser_id())
                        .with(user(CustomUserDetails.from(admin)))
                        .with(csrf())
                        .param("role", "CUSTOMER")
                        .param("status", "INACTIVE"))
                .andExpect(status().is3xxRedirection());

        assertThat(userStatus.get(customer.getUser_id())).as("locking evicted the cached status").isNull();
        mockMvc.perform(get("/order/order-list").cookie(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/authority/signin?*"));
    }
}
