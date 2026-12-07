package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response;

import java.math.BigDecimal;

public record ProductSuggestDto(
        Integer id,
        String name,
        String slug,
        String url,
        String imageUrl,
        BigDecimal effectivePrice) {}
