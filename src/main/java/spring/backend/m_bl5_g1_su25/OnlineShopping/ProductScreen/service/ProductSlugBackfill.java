package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.text.VietnameseTextUtils;

import java.util.List;

/**
 * Gives products created by SQL (migration V14's backfill, the sample seed) the same name-based slug and accent-free
 * search text that Product.syncSlugAndSearchText gives products saved through the app, so their URLs read
 * {@code /p/tai-nghe-sony-wh-1000xm5-1} instead of {@code /p/sp-1-1}. Old links keep working: the product page
 * redirects any slug to the canonical one. Idempotent, so it is safe to run on every start and on every instance.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProductSlugBackfill {

    private final ProductRepository productRepository;
    private final CacheEvictor cacheEvictor;
    private final PlatformTransactionManager transactionManager;

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        try {
            int updated = backfill();
            if (updated > 0) {
                log.info("Generated name-based slugs for {} product(s)", updated);
            }
        } catch (RuntimeException ex) {
            // A slug is cosmetic: never stop the app from serving because of it.
            log.warn("Could not generate product slugs", ex);
        }
    }

    /** Runs in its own transaction (called from the event listener in this bean, so not through a proxy). */
    public int backfill() {
        Integer updated = new TransactionTemplate(transactionManager).execute(status -> backfillInTransaction());
        return updated == null ? 0 : updated;
    }

    private int backfillInTransaction() {
        List<Object[]> rows = productRepository.findRowsWithPlaceholderSlug();
        int updated = 0;
        for (Object[] row : rows) {
            Integer id = ((Number) row[0]).intValue();
            String name = (String) row[1];
            String slug = VietnameseTextUtils.toSlug(name);
            if (slug == null || slug.isBlank()) {
                continue;
            }
            String searchText = VietnameseTextUtils.buildSearchText(name, (String) row[2], (String) row[3]);
            updated += productRepository.updateSlugAndSearchText(id, slug, searchText);
            cacheEvictor.productChanged(id);
        }
        return updated;
    }
}
