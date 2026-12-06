package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cart of a visitor who has not signed in. Kept in the HTTP session (stored in Redis by Spring Session)
 * as productId -> quantity only, never as entities, so it stays small and survives redeploys.
 * On sign-in it is merged into the persistent cart (see {@link CartItemService#mergeGuestCart}).
 */
@Service
@RequiredArgsConstructor
public class GuestCartService {

    public static final String SESSION_KEY = "GUEST_CART";
    static final int MAX_DISTINCT_ITEMS = 50;

    private final ProductRepository productRepository;

    /** Read-only snapshot; empty when the session has no guest cart. */
    public Map<Integer, Integer> items(HttpSession session) {
        Map<Integer, Integer> cart = cart(session, false);
        return cart == null ? Map.of() : Map.copyOf(cart);
    }

    public void add(HttpSession session, Integer productId, Integer quantity) {
        requirePositive(quantity);
        Product product = requireProduct(productId);
        Map<Integer, Integer> cart = cart(session, true);
        if (!cart.containsKey(productId) && cart.size() >= MAX_DISTINCT_ITEMS) {
            throw new BusinessException("Giỏ hàng đã đạt số lượng sản phẩm tối đa");
        }
        int total = cart.getOrDefault(productId, 0) + quantity;
        requireStock(product, total);
        cart.put(productId, total);
        save(session, cart);
    }

    public void update(HttpSession session, Integer productId, Integer quantity) {
        requirePositive(quantity);
        Map<Integer, Integer> cart = cart(session, true);
        if (!cart.containsKey(productId)) {
            throw new BusinessException("Sản phẩm không có trong giỏ hàng");
        }
        requireStock(requireProduct(productId), quantity);
        cart.put(productId, quantity);
        save(session, cart);
    }

    public void remove(HttpSession session, Integer productId) {
        Map<Integer, Integer> cart = cart(session, false);
        if (cart != null && cart.remove(productId) != null) {
            save(session, cart);
        }
    }

    public void clear(HttpSession session) {
        session.removeAttribute(SESSION_KEY);
    }

    public int count(HttpSession session) {
        return items(session).values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * Unsaved CartItem views for the cart page. cart_item_id carries the product id, which is what the
     * guest update/delete endpoints expect. Products that no longer exist are dropped.
     */
    public List<CartItem> view(HttpSession session) {
        Map<Integer, Integer> cart = items(session);
        if (cart.isEmpty()) {
            return List.of();
        }
        Map<Integer, Product> products = new LinkedHashMap<>();
        productRepository.findAllById(cart.keySet()).forEach(p -> products.put(p.getProduct_id(), p));
        List<CartItem> view = new ArrayList<>();
        cart.forEach((productId, qty) -> {
            Product product = products.get(productId);
            if (product != null) {
                view.add(CartItem.builder().cart_item_id(productId).product(product).quantity(qty).build());
            }
        });
        return view;
    }

    public BigDecimal total(List<CartItem> view) {
        return view.stream()
                .map(item -> item.getProduct().getEffectivePrice()
                        .setScale(2, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(item.getQuantity()))
                        .setScale(2, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), BigDecimal::add);
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, Integer> cart(HttpSession session, boolean create) {
        Object value = session.getAttribute(SESSION_KEY);
        if (value instanceof Map<?, ?> map) {
            return new LinkedHashMap<>((Map<Integer, Integer>) map);
        }
        return create ? new LinkedHashMap<>() : null;
    }

    /** Re-set the attribute after every change so Spring Session writes it back to Redis. */
    private void save(HttpSession session, Map<Integer, Integer> cart) {
        if (cart.isEmpty()) {
            session.removeAttribute(SESSION_KEY);
        } else {
            session.setAttribute(SESSION_KEY, new LinkedHashMap<>(cart));
        }
    }

    private Product requireProduct(Integer productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy sản phẩm"));
    }

    private static void requireStock(Product product, int quantity) {
        if (product.getQuantity() == null || product.getQuantity() < quantity) {
            throw new BusinessException("Sản phẩm '" + product.getName() + "' không đủ tồn kho");
        }
    }

    private static void requirePositive(Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new BusinessException("Số lượng sản phẩm phải lớn hơn 0");
        }
    }
}
