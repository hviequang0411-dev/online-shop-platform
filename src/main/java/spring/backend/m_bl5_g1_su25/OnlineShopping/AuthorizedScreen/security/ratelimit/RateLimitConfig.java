package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.ratelimit;

import io.lettuce.core.RedisURI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisConnectionDetails;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/** Chooses the bucket store with app.security.rate-limit.store (redis by default, memory for tests). */
@Configuration
public class RateLimitConfig {

    private static final String STORE_PROPERTY = "app.security.rate-limit.store";

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "redis", matchIfMissing = true)
    public RedisRateLimitBucketStore redisRateLimitBucketStore(RedisConnectionDetails connectionDetails,
                                                               RedisProperties redisProperties) {
        RedisConnectionDetails.Standalone standalone = connectionDetails.getStandalone();
        if (standalone == null) {
            throw new IllegalStateException("Redis rate limiting supports a standalone Redis only; set "
                    + STORE_PROPERTY + "=memory for sentinel/cluster setups");
        }
        RedisURI.Builder uri = RedisURI.builder()
                .withHost(standalone.getHost())
                .withPort(standalone.getPort())
                .withDatabase(standalone.getDatabase())
                .withSsl(redisProperties.getSsl().isEnabled())
                .withTimeout(redisProperties.getTimeout() != null ? redisProperties.getTimeout() : Duration.ofSeconds(2));
        String password = connectionDetails.getPassword();
        if (password != null && !password.isEmpty()) {
            String username = connectionDetails.getUsername();
            if (username != null && !username.isEmpty()) {
                uri.withAuthentication(username, password.toCharArray());
            } else {
                uri.withPassword(password.toCharArray());
            }
        }
        return new RedisRateLimitBucketStore(uri.build());
    }

    @Bean
    @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "memory")
    public InMemoryRateLimitBucketStore inMemoryRateLimitBucketStore() {
        return new InMemoryRateLimitBucketStore();
    }
}
