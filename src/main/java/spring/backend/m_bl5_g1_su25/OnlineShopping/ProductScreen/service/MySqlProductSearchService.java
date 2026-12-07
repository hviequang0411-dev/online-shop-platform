package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.request.ProductSearchCriteria;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.ProductSuggestDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.text.VietnameseTextUtils;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MySqlProductSearchService implements ProductSearchService {

    private static final String EFFECTIVE_PRICE_EXPR =
            "CASE WHEN p.sale_price > 0 AND p.sale_price < p.price THEN p.sale_price ELSE p.price END";

    @PersistenceContext
    private EntityManager entityManager;

    private final CategoryService categoryService;

    @Override
    @Transactional(readOnly = true)
    public Page<Product> search(ProductSearchCriteria criteria) {
        Pageable pageable = PageParams.of(criteria.getPage(), criteria.getSize());

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        Map<String, Object> params = new HashMap<>();

        if (criteria.getCategoryId() != null) {
            Set<Integer> categoryIds = categoryService.getSelfAndDescendantIds(criteria.getCategoryId());
            where.append(" AND EXISTS (SELECT 1 FROM product_category pc WHERE pc.product_id = p.product_id AND pc.category_id IN :categoryIds)");
            params.put("categoryIds", categoryIds);
        }

        if (criteria.getBrand() != null && !criteria.getBrand().isBlank()) {
            where.append(" AND LOWER(p.brand) = LOWER(:brand)");
            params.put("brand", criteria.getBrand().trim());
        }

        if (criteria.getMinPrice() != null) {
            where.append(" AND ").append(EFFECTIVE_PRICE_EXPR).append(" >= :minPrice");
            params.put("minPrice", criteria.getMinPrice());
        }

        if (criteria.getMaxPrice() != null) {
            where.append(" AND ").append(EFFECTIVE_PRICE_EXPR).append(" <= :maxPrice");
            params.put("maxPrice", criteria.getMaxPrice());
        }

        if (criteria.getMinRating() != null && criteria.getMinRating() > 0) {
            where.append(" AND p.rating >= :minRating");
            params.put("minRating", criteria.getMinRating());
        }

        applyKeywordClause(criteria.getKeyword(), where, params);

        String orderBy = resolveOrderBy(criteria.getSortBy());

        String countSql = "SELECT COUNT(*) FROM product p" + where;
        Query countQuery = entityManager.createNativeQuery(countSql);
        params.forEach(countQuery::setParameter);
        long total = ((Number) countQuery.getSingleResult()).longValue();

        if (total == 0) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        String selectSql = "SELECT p.* FROM product p" + where + " ORDER BY " + orderBy;
        Query dataQuery = entityManager.createNativeQuery(selectSql, Product.class);
        params.forEach(dataQuery::setParameter);
        dataQuery.setFirstResult((int) pageable.getOffset());
        dataQuery.setMaxResults(pageable.getPageSize());

        @SuppressWarnings("unchecked")
        List<Product> results = dataQuery.getResultList();
        return new PageImpl<>(results, pageable, total);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductSuggestDto> suggest(String query, int limit) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        int safeLimit = Math.max(1, Math.min(limit, 10));
        Page<Product> page = search(ProductSearchCriteria.builder()
                .keyword(query)
                .sortBy("best_selling")
                .page(0)
                .size(safeLimit)
                .build());
        return page.getContent().stream()
                .map(p -> {
                    String slug = (p.getSlug() != null && !p.getSlug().isBlank())
                            ? p.getSlug()
                            : VietnameseTextUtils.toSlug(p.getName());
                    BigDecimal effectivePrice = p.getEffectivePrice();
                    return new ProductSuggestDto(
                            p.getProduct_id(),
                            p.getName(),
                            slug,
                            "/p/" + slug + "-" + p.getProduct_id(),
                            p.getImageUrl(),
                            effectivePrice);
                })
                .toList();
    }

    private void applyKeywordClause(String keyword, StringBuilder where, Map<String, Object> params) {
        String normalized = VietnameseTextUtils.stripAccents(keyword);
        if (normalized.isEmpty()) {
            return;
        }
        String[] rawTokens = normalized.split(" ");
        List<String> fulltextTokens = new ArrayList<>();
        List<String> allTokens = new ArrayList<>();
        for (String t : rawTokens) {
            String clean = t.replaceAll("[^a-z0-9]", "");
            if (!clean.isEmpty()) {
                allTokens.add(clean);
                if (clean.length() >= 3) {
                    fulltextTokens.add("+" + clean + "*");
                }
            }
        }
        if (allTokens.isEmpty()) {
            return;
        }

        if (!fulltextTokens.isEmpty()) {
            String booleanQuery = String.join(" ", fulltextTokens);
            where.append(" AND (MATCH(p.search_text) AGAINST (:booleanQuery IN BOOLEAN MODE) OR (");
            params.put("booleanQuery", booleanQuery);
            appendTokenLikes(allTokens, where, params);
            where.append("))");
        } else {
            where.append(" AND (");
            appendTokenLikes(allTokens, where, params);
            where.append(")");
        }
    }

    private void appendTokenLikes(List<String> tokens, StringBuilder where, Map<String, Object> params) {
        for (int i = 0; i < tokens.size(); i++) {
            if (i > 0) {
                where.append(" AND ");
            }
            String paramName = "kwTok" + i;
            where.append("p.search_text LIKE :").append(paramName);
            params.put(paramName, "%" + tokens.get(i) + "%");
        }
    }

    private String resolveOrderBy(String sortBy) {
        if (sortBy == null) {
            return "p.created_at DESC, p.product_id DESC";
        }
        return switch (sortBy) {
            case "price_asc" -> EFFECTIVE_PRICE_EXPR + " ASC, p.product_id DESC";
            case "price_desc" -> EFFECTIVE_PRICE_EXPR + " DESC, p.product_id DESC";
            case "sold_count", "best_selling" -> "p.sold_count DESC, p.product_id DESC";
            case "rating" -> "p.rating DESC, p.review_count DESC, p.product_id DESC";
            default -> "p.created_at DESC, p.product_id DESC";
        };
    }
}
