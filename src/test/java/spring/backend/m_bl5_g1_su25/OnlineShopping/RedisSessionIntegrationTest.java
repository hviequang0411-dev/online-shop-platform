package spring.backend.m_bl5_g1_su25.OnlineShopping;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP sessions are stored in Redis (Spring Session), not in the servlet container. */
class RedisSessionIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessionRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void loginStoresSecurityContextInRedisAndCookieRestoresIt() throws Exception {
        assertThat(sessionRepository).isInstanceOf(RedisIndexedSessionRepository.class);

        User customer = createCustomerUser("redis_sess", "Secret@123");
        Cookie sessionCookie = loginAndGetSessionCookie(customer.getUsername(), "Secret@123", "10.40.0.1");
        String sessionId = decodeSessionId(sessionCookie);

        assertThat(redisTemplate.hasKey("onlineshop:session:sessions:" + sessionId))
                .as("session hash is stored in Redis")
                .isTrue();
        Map<String, ? extends Session> userSessions = sessionRepository.findByPrincipalName(customer.getUsername());
        assertThat(userSessions).containsKey(sessionId);
        assertThat(userSessions.get(sessionId).<Object>getAttribute("SPRING_SECURITY_CONTEXT")).isNotNull();

        mockMvc.perform(get("/order/order-list").cookie(sessionCookie))
                .andExpect(status().isOk());
    }

    @Test
    void deletingSessionFromRedisLogsUserOut() throws Exception {
        User customer = createCustomerUser("redis_del", "Secret@123");
        Cookie sessionCookie = loginAndGetSessionCookie(customer.getUsername(), "Secret@123", "10.40.0.2");

        sessionRepository.deleteById(decodeSessionId(sessionCookie));

        mockMvc.perform(get("/order/order-list").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/authority/signin"));
    }

    /** Spring Session's DefaultCookieSerializer Base64-encodes the session id in the cookie. */
    private static String decodeSessionId(Cookie cookie) {
        return new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8);
    }
}
