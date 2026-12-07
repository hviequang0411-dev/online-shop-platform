package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.ProductSuggestDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductSearchService;

import java.util.List;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchSuggestController {

    private final ProductSearchService productSearchService;

    @GetMapping("/suggest")
    public List<ProductSuggestDto> suggest(@RequestParam(name = "q", required = false) String query) {
        return productSearchService.suggest(query, 8);
    }
}
