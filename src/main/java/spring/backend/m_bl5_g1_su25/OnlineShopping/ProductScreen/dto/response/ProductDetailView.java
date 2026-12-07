package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response;

import lombok.Value;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.Status;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.text.VietnameseTextUtils;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * Cacheable data of the public product detail page (product/detail.html). Property names match the
 * Product entity so the template is unchanged.
 */
@Value
public class ProductDetailView implements Serializable {

    @Serial
    private static final long serialVersionUID = 2L;

    Integer product_id;
    String name;
    String slug;
    String canonicalPath;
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
    List<CategoryDto> breadcrumb;
    List<ProductImageDto> galleryImages;

    public static ProductDetailView from(Product product) {
        return from(product, List.of(), List.of());
    }

    public static ProductDetailView from(Product product,
                                         List<CategoryDto> breadcrumb,
                                         List<ProductImageDto> galleryImages) {
        String slug = (product.getSlug() != null && !product.getSlug().isBlank())
                ? product.getSlug()
                : VietnameseTextUtils.toSlug(product.getName());
        return new ProductDetailView(
                product.getProduct_id(),
                product.getName(),
                slug,
                "/p/" + slug + "-" + product.getProduct_id(),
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
                product.getSoldCount(),
                breadcrumb != null ? breadcrumb : List.of(),
                galleryImages != null ? galleryImages : List.of()
        );
    }
}
