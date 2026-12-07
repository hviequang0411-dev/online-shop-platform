package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.request;

import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;

@Value
@Builder
public class ProductSearchCriteria {
    String keyword;
    Integer categoryId;
    String brand;
    BigDecimal minPrice;
    BigDecimal maxPrice;
    Double minRating;
    String sortBy;
    int page;
    int size;
}
