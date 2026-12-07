package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.CategoryRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheNames;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Catalog data is cached in Redis and evicted when products or categories change. */
class CatalogCacheIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private CategoryRepository categoryRepository;

    @Test
    void productDetailIsCachedInRedisAndEvictedWhenStaffUpdatesProduct() throws Exception {
        assertThat(cacheManager).isInstanceOf(RedisCacheManager.class);
        Product product = createProduct("Cache Phone Original", new BigDecimal("1000000.00"), 10);
        Integer id = product.getProduct_id();

        String canonicalOriginal = "/p/cache-phone-original-" + id;
        mockMvc.perform(get("/product/detailproduct/" + id))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", canonicalOriginal));

        mockMvc.perform(get(canonicalOriginal))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cache Phone Original")));
        assertThat(productDetailCache().get(id)).as("detail page populated the cache").isNotNull();
        assertThat(redisTemplate.hasKey("onlineshop:cache:productDetail::" + id)).isTrue();

        User staff = createStaffUser("cache_staff", "Secret@123");
        mockMvc.perform(post("/product/update/" + id)
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("name", "Cache Phone Updated")
                        .param("description", "Updated description")
                        .param("price", "1200000")
                        .param("importPrice", "800000")
                        .param("discount", "0")
                        .param("quantity", "10")
                        .param("status", "IN_STOCK"))
                .andExpect(status().is3xxRedirection());

        assertThat(productDetailCache().get(id)).as("update evicted the cached detail").isNull();
        mockMvc.perform(get("/p/cache-phone-updated-" + id))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cache Phone Updated")))
                .andExpect(content().string(not(containsString("Cache Phone Original"))));
    }

    @Test
    void homePageBlocksAreEvictedWhenAProductIsCreated() throws Exception {
        mockMvc.perform(get("/guest")).andExpect(status().isOk());
        Cache homePage = cacheManager.getCache(CacheNames.HOME_PAGE);
        assertThat(homePage).isNotNull();
        assertThat(homePage.get("hottest")).as("home page populated the cache").isNotNull();

        Product created = createProduct("Brand New Arrival " + UUID.randomUUID(), new BigDecimal("50000.00"), 5);

        assertThat(homePage.get("hottest")).as("new product evicted home blocks").isNull();
        mockMvc.perform(get("/guest"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(created.getName())));
    }

    @Test
    void categoryListIsEvictedWhenACategoryIsAdded() throws Exception {
        mockMvc.perform(get("/api/categories")).andExpect(status().isOk());
        Cache categories = cacheManager.getCache(CacheNames.CATEGORIES);
        assertThat(categories).isNotNull();
        assertThat(categories.get("all")).isNotNull();

        String name = "Danh mục " + UUID.randomUUID().toString().substring(0, 8);
        categoryRepository.save(Category.builder().name(name).build());

        assertThat(categories.get("all")).as("new category evicted the list").isNull();
        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(name)));
    }

    private Cache productDetailCache() {
        Cache cache = cacheManager.getCache(CacheNames.PRODUCT_DETAIL);
        assertThat(cache).isNotNull();
        return cache;
    }
}
