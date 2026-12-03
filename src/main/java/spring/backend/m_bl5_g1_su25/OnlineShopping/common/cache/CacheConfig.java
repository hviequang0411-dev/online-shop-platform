package spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache;

import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;

/**
 * Spring Cache on Redis (spring.cache.type=redis). Values are JDK-serialized DTOs, never JPA entities.
 * spring.cache.type=simple or none switches the store without touching the @Cacheable code.
 */
@Configuration
@EnableCaching
@EnableConfigurationProperties(CacheTtlProperties.class)
public class CacheConfig implements CachingConfigurer {

    /** Applies app.cache.ttl.&lt;cache&gt; on top of the spring.cache.redis defaults. */
    @Bean
    public RedisCacheManagerBuilderCustomizer perCacheTtlCustomizer(CacheTtlProperties properties,
                                                                    RedisConnectionFactory connectionFactory) {
        return builder -> {
            // cache.clear() uses SCAN instead of the default blocking KEYS command.
            builder.cacheWriter(RedisCacheWriter.nonLockingRedisCacheWriter(connectionFactory, BatchStrategies.scan(1000)));
            RedisCacheConfiguration defaults = builder.cacheDefaults();
            properties.getTtl().forEach((cacheName, ttl) ->
                    builder.withCacheConfiguration(cacheName, defaults.entryTtl(ttl)));
        };
    }

    /** A Redis outage degrades to database reads instead of failing the request. */
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler(true);
    }
}
