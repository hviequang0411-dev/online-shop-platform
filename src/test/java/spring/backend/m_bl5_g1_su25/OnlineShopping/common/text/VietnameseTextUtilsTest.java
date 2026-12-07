package spring.backend.m_bl5_g1_su25.OnlineShopping.common.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VietnameseTextUtilsTest {

    @Test
    void stripAccentsHandlesVietnameseDiacriticsAndLetterD() {
        assertEquals("dong ho thong minh dien tu", VietnameseTextUtils.stripAccents("Đồng hồ thông minh điện tử"));
        assertEquals("noi chien khong dau philips", VietnameseTextUtils.stripAccents("Nồi chiên không dầu Philips"));
    }

    @Test
    void toSlugGeneratesUrlSafeCanonicalSlug() {
        assertEquals("dong-ho-deo-tay-the-thao", VietnameseTextUtils.toSlug("Đồng hồ đeo tay thể thao!"));
        assertEquals("san-pham", VietnameseTextUtils.toSlug("   "));
    }

    @Test
    void buildSearchTextIncludesOriginalAndStrippedVariants() {
        String text = VietnameseTextUtils.buildSearchText("Đèn học LED", "Rạng Đông", "Ánh sáng bảo vệ mắt");
        assertTrue(text.contains("den hoc led"));
        assertTrue(text.contains("rang dong"));
        assertTrue(text.contains("đèn học led"));
    }
}
