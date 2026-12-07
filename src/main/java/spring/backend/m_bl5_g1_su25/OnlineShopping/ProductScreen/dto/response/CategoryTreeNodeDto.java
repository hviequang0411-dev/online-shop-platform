package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public record CategoryTreeNodeDto(
        Integer categoryId,
        String name,
        String slug,
        Integer parentId,
        List<CategoryTreeNodeDto> children) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public CategoryTreeNodeDto(Integer categoryId, String name, String slug, Integer parentId) {
        this(categoryId, name, slug, parentId, new ArrayList<>());
    }
}
