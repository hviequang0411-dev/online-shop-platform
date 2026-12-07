package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service;

import org.springframework.data.domain.Page;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.request.ProductSearchCriteria;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.ProductSuggestDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;

import java.util.List;

public interface ProductSearchService {

    Page<Product> search(ProductSearchCriteria criteria);

    List<ProductSuggestDto> suggest(String query, int limit);
}
