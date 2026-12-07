package spring.backend.m_bl5_g1_su25.OnlineShopping.Review.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EligibleReviewItemDto(
        Integer orderId,
        LocalDateTime orderDate,
        Integer productId,
        String productName,
        String productSlug,
        String productImageUrl,
        BigDecimal productEffectivePrice) {
}
