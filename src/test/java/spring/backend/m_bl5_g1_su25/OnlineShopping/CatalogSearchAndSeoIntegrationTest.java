package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.ProductImage;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.Status;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.CategoryRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductImageRepository;

import java.math.BigDecimal;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CatalogSearchAndSeoIntegrationTest extends AbstractIntegrationTest {

    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductImageRepository productImageRepository;

    @Test
    void categoryTreeParentFilterFulltextSearchAndSuggestWorkWithVietnamese() throws Exception {
        Category root = categoryRepository.save(Category.builder()
                .name("Thiết Bị Điện Gia Dụng")
                .slug("thiet-bi-dien-gia-dung")
                .build());
        Category child = categoryRepository.save(Category.builder()
                .name("Đèn Bàn Học")
                .parentId(root.getCategory_id())
                .slug("den-ban-hoc")
                .build());

        Product lamp = new Product();
        lamp.setName("Đèn học chống cận Rạng Đông");
        lamp.setBrand("Rạng Đông");
        lamp.setDescription("Bóng LED siêu sáng tiết kiệm điện. ".repeat(20)); // > 500 chars tests TEXT column
        lamp.setPrice(new BigDecimal("420000.00"));
        lamp.setImportPrice(new BigDecimal("250000.00"));
        lamp.setSalePrice(new BigDecimal("350000.00"));
        lamp.setQuantity(15);
        lamp.setStatus(Status.IN_STOCK);
        lamp.setImageUrl("/uploads/philips_airfryer.jpg");
        lamp.setCategories(Set.of(child));
        lamp = productRepository.save(lamp);

        productImageRepository.save(ProductImage.builder()
                .product(lamp)
                .url("/uploads/philips_airfryer.jpg")
                .thumbnailUrl("/uploads/philips_airfryer.jpg")
                .sortOrder(0)
                .build());

        // Parent category query includes child category products
        mockMvc.perform(get("/product/list").param("category_id", String.valueOf(root.getCategory_id())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đèn học chống cận Rạng Đông")));

        // Category tree JSON exposes parent -> children hierarchy
        mockMvc.perform(get("/api/categories/tree"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[?(@.slug=='thiet-bi-dien-gia-dung')].children[0].slug")
                        .value("den-ban-hoc"));

        // Accent-free search including 'đ -> d' finds the Vietnamese product
        mockMvc.perform(get("/product/list").param("keyword", "den hoc rang dong"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đèn học chống cận Rạng Đông")));

        mockMvc.perform(get("/api/search/suggest").param("q", "den hoc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].url").value("/p/" + lamp.getSlug() + "-" + lamp.getProduct_id()));

        // Legacy URL 301-redirects to canonical SEO path, and canonical renders OG tags + breadcrumb + gallery
        String canonicalPath = "/p/" + lamp.getSlug() + "-" + lamp.getProduct_id();
        mockMvc.perform(get("/product/detailproduct/" + lamp.getProduct_id()))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", canonicalPath));

        mockMvc.perform(get(canonicalPath))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<link rel=\"canonical\" href=\"https://shop.test.local" + canonicalPath + "\"")))
                .andExpect(content().string(containsString("property=\"og:title\" content=\"Đèn học chống cận Rạng Đông\"")))
                .andExpect(content().string(containsString("Thiết Bị Điện Gia Dụng")));

        // Sitemap & robots.txt expose canonical product URLs
        mockMvc.perform(get("/sitemap.xml"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("https://shop.test.local" + canonicalPath)));

        mockMvc.perform(get("/robots.txt"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sitemap: https://shop.test.local/sitemap.xml")));

        // Malformed priceRange and negative page bounds degrade gracefully instead of 500
        mockMvc.perform(get("/product/list")
                        .param("priceRange", "invalid-range")
                        .param("page", "-3")
                        .param("size", "999"))
                .andExpect(status().isOk());
    }
}
