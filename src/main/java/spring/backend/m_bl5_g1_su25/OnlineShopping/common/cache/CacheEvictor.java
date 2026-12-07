package spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Evicts cache entries once the surrounding transaction has committed. Evicting earlier would let a
 * concurrent reader put the old, still-committed row back into the cache. Without a transaction the
 * eviction happens immediately.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CacheEvictor {

    private final CacheManager cacheManager;

    /** A product was created, edited or deleted: its detail and every home page block may be stale. */
    public void productChanged(Integer productId) {
        afterCommit(() -> {
            evictKey(CacheNames.PRODUCT_DETAIL, productId);
            clear(CacheNames.HOME_PAGE);
        });
    }

    /** Only stock/sold count moved (checkout, cancellation): the home blocks expire on their short TTL. */
    public void productStockChanged(Integer productId) {
        afterCommit(() -> evictKey(CacheNames.PRODUCT_DETAIL, productId));
    }

    public void categoriesChanged() {
        afterCommit(() -> clear(CacheNames.CATEGORIES));
    }

    public void userStatusChanged(Integer userId) {
        afterCommit(() -> evictKey(CacheNames.USER_STATUS, userId));
    }

    public void homePageChanged() {
        afterCommit(() -> clear(CacheNames.HOME_PAGE));
    }

    public void adminDashboardChanged() {
        afterCommit(() -> clear(CacheNames.ADMIN_DASHBOARD));
    }

    private void evictKey(String cacheName, Object key) {
        if (key == null) {
            return;
        }
        Cache cache = cacheManager.getCache(cacheName);
        if (cache != null) {
            cache.evict(key);
        }
    }

    private void clear(String cacheName) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache != null) {
            cache.clear();
        }
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    runSafely(action);
                }
            });
        } else {
            runSafely(action);
        }
    }

    /** The data change is already committed; a cache outage must not turn it into an error response. */
    private static void runSafely(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.warn("Cache eviction failed; entries will expire on their TTL", ex);
        }
    }
}
