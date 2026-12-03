package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;

import java.time.Duration;

/**
 * Buckets in the memory of this JVM (app.security.rate-limit.store=memory). Limits are per instance, so
 * use it only for a single instance or tests.
 */
public class InMemoryRateLimitBucketStore implements RateLimitBucketStore {

    // Bounded and self-expiring so spoofed/rotating clients cannot grow memory without limit.
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(100_000)
            .expireAfterAccess(Duration.ofMinutes(10))
            .build();

    @Override
    public boolean tryConsume(String key, int capacityPerMinute) {
        return buckets.get(key, k -> Bucket.builder()
                        .addLimit(limit -> limit.capacity(capacityPerMinute)
                                .refillGreedy(capacityPerMinute, Duration.ofMinutes(1)))
                        .build())
                .tryConsume(1);
    }

    @Override
    public void reset() {
        buckets.invalidateAll();
    }
}
