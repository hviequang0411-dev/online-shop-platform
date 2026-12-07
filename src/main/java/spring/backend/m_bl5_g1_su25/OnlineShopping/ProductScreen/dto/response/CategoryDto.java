package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response;

import lombok.Value;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;

import java.io.Serial;
import java.io.Serializable;

/** Cacheable view of a category; property names match the entity so templates keep working. */
@Value
public class CategoryDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 2L;

    Integer category_id;
    String name;
    Integer parentId;
    String slug;

    public static CategoryDto from(Category category) {
        return new CategoryDto(
                category.getCategory_id(),
                category.getName(),
                category.getParentId(),
                category.getSlug());
    }
}
