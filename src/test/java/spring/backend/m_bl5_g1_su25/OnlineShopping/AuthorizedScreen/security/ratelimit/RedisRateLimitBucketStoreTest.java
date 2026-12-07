package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.ratelimit;

import io.lettuce.core.RedisURI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two store instances stand for two application instances: they must share one bucket through Redis.
 * Uses the Redis Testcontainer of AbstractIntegrationTest without starting a Spring context.
 */
class RedisRateLimitBucketStoreTest {

    private RedisRateLimitBucketStore instanceA;
    private RedisRateLimitBucketStore instanceB;

    @BeforeEach
    void connect() {
        RedisURI uri = RedisURI.create(AbstractIntegrationTest.REDIS.getHost(),
                AbstractIntegrationTest.REDIS.getMappedPort(6379));
        instanceA = new RedisRateLimitBucketStore(uri);
        instanceB = new RedisRateLimitBucketStore(uri);
    }

    @AfterEach
    void disconnect() {
        instanceA.destroy();
        instanceB.destroy();
    }

    @Test
    void limitIsSharedAcrossInstances() {
        String key = "10.60.0.1:/authority/signin:" + UUID.randomUUID();

        for (int i = 0; i < 3; i++) {
            assertThat(instanceA.tryConsume(key, 5)).isTrue();
        }
        assertThat(instanceB.tryConsume(key, 5)).isTrue();
        assertThat(instanceB.tryConsume(key, 5)).isTrue();

        assertThat(instanceA.tryConsume(key, 5)).as("6th request across both instances is rejected").isFalse();
        assertThat(instanceB.tryConsume(key, 5)).isFalse();
        assertThat(instanceA.tryConsume("other-client:" + key, 5)).as("other clients are unaffected").isTrue();
    }

    @Test
    void resetDropsBucketsStoredInRedis() {
        String key = "10.60.0.2:/authority/forgot-password:" + UUID.randomUUID();
        assertThat(instanceA.tryConsume(key, 1)).isTrue();
        assertThat(instanceB.tryConsume(key, 1)).isFalse();

        instanceA.reset();

        assertThat(instanceB.tryConsume(key, 1)).isTrue();
    }

    @Test
    void unreachableRedisDoesNotFailConstructionAndRequestsAreAllowed() {
        // Nothing listens on port 1: construction must not connect, and every request fails open.
        RedisURI unreachable = RedisURI.builder()
                .withHost("127.0.0.1")
                .withPort(1)
                .withTimeout(java.time.Duration.ofSeconds(1))
                .build();
        RedisRateLimitBucketStore store = new RedisRateLimitBucketStore(unreachable);
        try {
            for (int i = 0; i < 5; i++) {
                assertThat(store.tryConsume("down:" + i, 1)).isTrue();
                assertThat(store.tryConsume("down:" + i, 1)).isTrue();
            }
            store.reset();
        } finally {
            store.destroy();
        }
    }
}
