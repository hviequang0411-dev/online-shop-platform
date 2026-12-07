package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.CategoryDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.CategoryTreeNodeDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.CategoryRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheNames;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CategoryService {
    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    /** Evicted by CatalogCacheListener when a category is written. */
    @Cacheable(cacheNames = CacheNames.CATEGORIES, key = "'all'")
    public List<CategoryDto> getAllCategories() {
        return categoryRepository.findAll().stream()
                .map(CategoryDto::from)
                .sorted(Comparator.comparing(CategoryDto::getCategory_id))
                .toList();
    }

    @Cacheable(cacheNames = CacheNames.CATEGORIES, key = "'tree'")
    public List<CategoryTreeNodeDto> getCategoryTree() {
        List<Category> all = categoryRepository.findAll().stream()
                .sorted(Comparator.comparing(Category::getCategory_id))
                .toList();
        Map<Integer, CategoryTreeNodeDto> nodesById = new LinkedHashMap<>();
        for (Category c : all) {
            nodesById.put(c.getCategory_id(),
                    new CategoryTreeNodeDto(c.getCategory_id(), c.getName(), c.getSlug(), c.getParentId()));
        }
        List<CategoryTreeNodeDto> roots = new ArrayList<>();
        for (CategoryTreeNodeDto node : nodesById.values()) {
            if (node.parentId() != null && nodesById.containsKey(node.parentId())
                    && !node.parentId().equals(node.categoryId())) {
                nodesById.get(node.parentId()).children().add(node);
            } else {
                roots.add(node);
            }
        }
        return roots;
    }

    public Set<Integer> getSelfAndDescendantIds(Integer categoryId) {
        if (categoryId == null) {
            return Set.of();
        }
        List<Category> all = categoryRepository.findAll();
        Map<Integer, List<Integer>> childrenMap = new HashMap<>();
        boolean exists = false;
        for (Category c : all) {
            if (c.getCategory_id().equals(categoryId)) {
                exists = true;
            }
            if (c.getParentId() != null) {
                childrenMap.computeIfAbsent(c.getParentId(), k -> new ArrayList<>()).add(c.getCategory_id());
            }
        }
        if (!exists) {
            return Set.of(categoryId);
        }
        Set<Integer> result = new LinkedHashSet<>();
        Deque<Integer> queue = new ArrayDeque<>();
        queue.add(categoryId);
        while (!queue.isEmpty()) {
            Integer current = queue.poll();
            if (result.add(current)) {
                List<Integer> kids = childrenMap.get(current);
                if (kids != null) {
                    queue.addAll(kids);
                }
            }
        }
        return result;
    }

    public List<CategoryDto> getBreadcrumb(Integer categoryId) {
        if (categoryId == null) {
            return List.of();
        }
        Map<Integer, Category> byId = new HashMap<>();
        for (Category c : categoryRepository.findAll()) {
            byId.put(c.getCategory_id(), c);
        }
        List<CategoryDto> trail = new ArrayList<>();
        Set<Integer> visited = new HashSet<>();
        Integer currentId = categoryId;
        while (currentId != null && visited.add(currentId)) {
            Category c = byId.get(currentId);
            if (c == null) {
                break;
            }
            trail.add(CategoryDto.from(c));
            currentId = c.getParentId();
        }
        Collections.reverse(trail);
        return trail;
    }
}
