package spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class RecentlyViewedService {

    public static final String SESSION_KEY = "RECENTLY_VIEWED_IDS";
    public static final int MAX_ITEMS = 20;

    private final ProductRepository productRepository;

    public void recordView(HttpSession session, Integer productId) {
        if (session == null || productId == null) {
            return;
        }
        List<Integer> current = readIds(session);
        current.removeIf(id -> Objects.equals(id, productId));
        current.add(0, productId);
        while (current.size() > MAX_ITEMS) {
            current.remove(current.size() - 1);
        }
        session.setAttribute(SESSION_KEY, current);
    }

    @Transactional(readOnly = true)
    public List<Product> getRecentlyViewedProducts(HttpSession session, Integer excludeProductId, int limit) {
        if (session == null || limit <= 0) {
            return List.of();
        }
        List<Integer> ids = readIds(session).stream()
                .filter(id -> !Objects.equals(id, excludeProductId))
                .limit(limit)
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Integer, Product> byId = new LinkedHashMap<>();
        for (Product product : productRepository.findAllById(ids)) {
            byId.put(product.getProduct_id(), product);
        }
        List<Product> ordered = new ArrayList<>(ids.size());
        for (Integer id : ids) {
            Product product = byId.get(id);
            if (product != null) {
                ordered.add(product);
            }
        }
        return ordered;
    }

    @SuppressWarnings("unchecked")
    private List<Integer> readIds(HttpSession session) {
        Object attr = session.getAttribute(SESSION_KEY);
        if (attr instanceof List<?> rawList) {
            List<Integer> copy = new ArrayList<>(rawList.size());
            for (Object item : rawList) {
                if (item instanceof Integer intId) {
                    copy.add(intId);
                } else if (item instanceof Number num) {
                    copy.add(num.intValue());
                }
            }
            return copy;
        }
        return new ArrayList<>();
    }
}
