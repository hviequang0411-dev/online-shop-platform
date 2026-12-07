package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.CategoryDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.CategoryService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public Map<String, Object> getAllCategories() {
        List<CategoryDto> categories = categoryService.getAllCategories();
        Map<String, Object> response = new HashMap<>();
        response.put("categories", categories);
        return response;
    }

    @GetMapping("/tree")
    public Map<String, Object> getCategoryTree() {
        Map<String, Object> response = new HashMap<>();
        response.put("categories", categoryService.getCategoryTree());
        return response;
    }
}
