package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductSlugBackfill;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductSlugBackfillIntegrationTest extends AbstractIntegrationTest {

    @Autowired private ProductSlugBackfill productSlugBackfill;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void placeholderSlugsWrittenBySqlBecomeNameBasedAndOldLinksRedirect() throws Exception {
        Product placeholder = createProduct("Nồi chiên không dầu Philips", new BigDecimal("1990000.00"), 5);
        Product realSlug = createProduct("SP Tai nghe chụp tai", new BigDecimal("990000.00"), 5);
        Integer id = placeholder.getProduct_id();
        // What V14 and the sample seed leave behind: a placeholder slug and search text without the unaccented form.
        jdbcTemplate.update("UPDATE product SET slug = CONCAT('sp-', product_id), search_text = LOWER(name) WHERE product_id = ?", id);

        assertThat(productSlugBackfill.backfill()).isGreaterThanOrEqualTo(1);

        assertThat(jdbcTemplate.queryForObject("SELECT slug FROM product WHERE product_id = ?", String.class, id))
                .isEqualTo("noi-chien-khong-dau-philips");
        assertThat(jdbcTemplate.queryForObject("SELECT search_text FROM product WHERE product_id = ?", String.class, id))
                .contains("noi chien khong dau");
        // A real slug that merely starts with "sp-" is left alone.
        assertThat(jdbcTemplate.queryForObject("SELECT slug FROM product WHERE product_id = ?", String.class,
                realSlug.getProduct_id())).isEqualTo("sp-tai-nghe-chup-tai");

        mockMvc.perform(get("/p/sp-" + id + "-" + id))
                .andExpect(status().isMovedPermanently())
                .andExpect(redirectedUrl("/p/noi-chien-khong-dau-philips-" + id));
        mockMvc.perform(get("/p/noi-chien-khong-dau-philips-" + id)).andExpect(status().isOk());
    }
}
