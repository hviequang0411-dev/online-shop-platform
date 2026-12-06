package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;
import org.springframework.beans.factory.ObjectProvider;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;

/**
 * Evicts catalog caches whenever a Product or Category row is written through JPA, whichever service or
 * import did it. Bulk JPQL updates (stock deduction/restoration) bypass entity callbacks and evict
 * explicitly in OrderServiceImpl. Instantiated by Hibernate through Spring's bean container.
 */
public class CatalogCacheListener {

    private final ObjectProvider<CacheEvictor> cacheEvictor;

    public CatalogCacheListener(ObjectProvider<CacheEvictor> cacheEvictor) {
        this.cacheEvictor = cacheEvictor;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    void onCatalogWrite(Object entity) {
        CacheEvictor evictor = cacheEvictor.getIfAvailable();
        if (evictor == null) {
            return;
        }
        if (entity instanceof Product product) {
            evictor.productChanged(product.getProduct_id());
        } else if (entity instanceof Category) {
            evictor.categoriesChanged();
        }
    }
}
