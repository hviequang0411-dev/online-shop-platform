package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.ratelimit;

import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.ScanCursor;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;

import java.time.Duration;

/**
 * Buckets stored in Redis through Bucket4j's compare-and-swap Lettuce proxy manager, so every instance
 * shares the same limit for a client. Keys expire once a bucket would be full again.
 * If Redis cannot be reached the request is allowed (fail open): the per-account login lockout still
 * protects passwords, and a Redis outage must not lock everybody out of signing in.
 * The connection is opened on first use, not at startup, so a Redis outage at boot does not stop the app; after a
 * failed attempt the store fails open without retrying for {@link #RETRY_AFTER}, so requests do not each wait for a
 * connect timeout. Once connected, Lettuce reconnects on its own.
 */
@Slf4j
public class RedisRateLimitBucketStore implements RateLimitBucketStore, DisposableBean {

    static final String KEY_PREFIX = "onlineshop:rate-limit:";
    static final Duration RETRY_AFTER = Duration.ofSeconds(5);

    private final RedisClient client;
    private volatile StatefulRedisConnection<String, byte[]> connection;
    private volatile LettuceBasedProxyManager<String> proxyManager;
    private volatile long nextAttemptNanos;

    public RedisRateLimitBucketStore(RedisURI redisUri) {
        this.client = RedisClient.create(redisUri);
    }

    @Override
    public boolean tryConsume(String key, int capacityPerMinute) {
        try {
            LettuceBasedProxyManager<String> manager = proxyManager();
            if (manager == null) {
                return true;
            }
            return manager.builder()
                    .build(KEY_PREFIX + key, () -> configuration(capacityPerMinute))
                    .tryConsume(1);
        } catch (RuntimeException ex) {
            log.warn("Rate limit store unavailable, allowing request for {}", key, ex);
            return true;
        }
    }

    @Override
    public void reset() {
        if (proxyManager() == null) {
            return;
        }
        RedisCommands<String, byte[]> commands = connection.sync();
        ScanArgs args = ScanArgs.Builder.matches(KEY_PREFIX + "*").limit(500);
        ScanCursor cursor = ScanCursor.INITIAL;
        do {
            KeyScanCursor<String> page = commands.scan(cursor, args);
            if (!page.getKeys().isEmpty()) {
                commands.del(page.getKeys().toArray(String[]::new));
            }
            cursor = page;
        } while (!cursor.isFinished());
    }

    /** The proxy manager, connecting first if needed; null while Redis is unreachable and the retry delay runs. */
    private LettuceBasedProxyManager<String> proxyManager() {
        LettuceBasedProxyManager<String> manager = proxyManager;
        if (manager != null) {
            return manager;
        }
        synchronized (this) {
            if (proxyManager != null) {
                return proxyManager;
            }
            if (System.nanoTime() - nextAttemptNanos < 0) {
                return null;
            }
            try {
                connection = client.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE));
                proxyManager = Bucket4jLettuce.casBasedBuilder(connection)
                        .expirationAfterWrite(ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofMinutes(1)))
                        .build();
                return proxyManager;
            } catch (RuntimeException ex) {
                nextAttemptNanos = System.nanoTime() + RETRY_AFTER.toNanos();
                log.warn("Could not connect the rate limit store to Redis; allowing requests and retrying in {}s",
                        RETRY_AFTER.toSeconds(), ex);
                return null;
            }
        }
    }

    @Override
    public void destroy() {
        StatefulRedisConnection<String, byte[]> current = connection;
        if (current != null) {
            current.close();
        }
        client.shutdown();
    }

    private static BucketConfiguration configuration(int capacityPerMinute) {
        return BucketConfiguration.builder()
                .addLimit(limit -> limit.capacity(capacityPerMinute).refillGreedy(capacityPerMinute, Duration.ofMinutes(1)))
                .build();
    }
}
