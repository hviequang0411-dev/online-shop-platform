package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response;

import lombok.Value;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.Status;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Cacheable data of the public product detail page (product/detail.html). Property names match the
 * Product entity so the template is unchanged.
 */
@Value
public class ProductDetailView implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    Integer product_id;
    String name;
    String description;
    String instruc;
    String feature;
    String expiry;
    String origin;
    String brand;
    String sku;
    String imageUrl;
    BigDecimal price;
    BigDecimal salePrice;
    int discount;
    Integer quantity;
    Status status;
    double rating;
    int reviewCount;
    int soldCount;

    public static ProductDetailView from(Product product) {
        return new ProductDetailView(
                product.getProduct_id(),
                product.getName(),
                product.getDescription(),
                product.getInstruc(),
                product.getFeature(),
                product.getExpiry(),
                product.getOrigin(),
                product.getBrand(),
                product.getSku(),
                product.getImageUrl(),
                product.getPrice(),
                product.getSalePrice(),
                product.getDiscount(),
                product.getQuantity(),
                product.getStatus(),
                product.getRating(),
                product.getReviewCount(),
                product.getSoldCount()
        );
    }
}
