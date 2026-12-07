package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response;

import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.ProductImage;

import java.io.Serial;
import java.io.Serializable;

public record ProductImageDto(
        Integer imageId,
        String url,
        String thumbnailUrl,
        int sortOrder) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public static ProductImageDto from(ProductImage image) {
        return new ProductImageDto(
                image.getImageId(),
                image.getUrl(),
                image.getThumbnailUrl() != null ? image.getThumbnailUrl() : image.getUrl(),
                image.getSortOrder() != null ? image.getSortOrder() : 0);
    }
}
