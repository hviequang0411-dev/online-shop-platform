package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.repository.CartItemRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GuestCartService {

    public static final String SESSION_GUEST_CART_KEY = "GUEST_CART";

    private final ProductRepository productRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;

    public void addToCart(HttpSession session, Integer productId, int quantity) {
        if (productId == null || quantity <= 0) {
            throw new BusinessException("Số lượng sản phẩm phải lớn hơn 0");
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm"));
        int available = product.getQuantity() != null ? product.getQuantity() : 0;
        if (available <= 0) {
            throw new BusinessException("Sản phẩm đã hết hàng");
        }

        LinkedHashMap<Integer, Integer> cart = readMap(session);
        int current = cart.getOrDefault(productId, 0);
        int updated = current + quantity;
        if (updated > available) {
            throw new BusinessException("Số lượng vượt quá tồn kho (" + available + ")");
        }
        cart.put(productId, updated);
        saveMap(session, cart);
    }

    public void updateCartItem(HttpSession session, Integer productId, int quantity) {
        if (session == null || productId == null) {
            return;
        }
        LinkedHashMap<Integer, Integer> cart = readMap(session);
        if (quantity <= 0) {
            cart.remove(productId);
            saveMap(session, cart);
            return;
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm"));
        int available = product.getQuantity() != null ? product.getQuantity() : 0;
        if (quantity > available) {
            throw new BusinessException("Số lượng vượt quá tồn kho (" + available + ")");
        }
        cart.put(productId, quantity);
        saveMap(session, cart);
    }

    public void deleteCartItem(HttpSession session, Integer productId) {
        if (session == null || productId == null) {
            return;
        }
        LinkedHashMap<Integer, Integer> cart = readMap(session);
        if (cart.remove(productId) != null) {
            saveMap(session, cart);
        }
    }

    public int getCartItemCount(HttpSession session) {
        if (session == null) {
            return 0;
        }
        LinkedHashMap<Integer, Integer> cart = readMap(session);
        int sum = 0;
        for (Integer qty : cart.values()) {
            if (qty != null && qty > 0) {
                sum += qty;
            }
        }
        return sum;
    }

    @Transactional(readOnly = true)
    public List<CartItem> buildTransientCartItems(HttpSession session) {
        if (session == null) {
            return List.of();
        }
        LinkedHashMap<Integer, Integer> cart = readMap(session);
        if (cart.isEmpty()) {
            return List.of();
        }

        Map<Integer, Product> productsById = productRepository.findAllById(cart.keySet()).stream()
                .collect(Collectors.toMap(Product::getProduct_id, Function.identity()));

        List<CartItem> items = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : cart.entrySet()) {
            Product product = productsById.get(entry.getKey());
            Integer qty = entry.getValue();
            if (product == null || qty == null || qty <= 0) {
                continue;
            }
            int available = product.getQuantity() != null ? product.getQuantity() : 0;
            int cappedQty = available > 0 ? Math.min(qty, available) : qty;
            CartItem transientItem = new CartItem();
            // For guest items, cart_item_id carries productId so update/delete forms target the product cleanly.
            transientItem.setCart_item_id(product.getProduct_id());
            transientItem.setProduct(product);
            transientItem.setQuantity(cappedQty);
            transientItem.setUser(null);
            items.add(transientItem);
        }
        return items;
    }

    @Transactional
    public void mergeIntoUserCart(HttpSession session, Integer userId) {
        if (session == null || userId == null) {
            return;
        }
        LinkedHashMap<Integer, Integer> cart = readMap(session);
        if (cart.isEmpty()) {
            return;
        }
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return;
        }

        for (Map.Entry<Integer, Integer> entry : cart.entrySet()) {
            Integer productId = entry.getKey();
            Integer guestQty = entry.getValue();
            if (productId == null || guestQty == null || guestQty <= 0) {
                continue;
            }
            Product product = productRepository.findById(productId).orElse(null);
            if (product == null || product.getQuantity() == null || product.getQuantity() <= 0) {
                continue;
            }
            int maxStock = product.getQuantity();
            CartItem existing = cartItemRepository.findByUser_UserIdAndProduct_ProductId(userId, productId);
            if (existing != null) {
                int combined = existing.getQuantity() + guestQty;
                existing.setQuantity(Math.min(combined, maxStock));
                cartItemRepository.save(existing);
            } else {
                CartItem created = new CartItem();
                created.setUser(user);
                created.setProduct(product);
                created.setQuantity(Math.min(guestQty, maxStock));
                cartItemRepository.save(created);
            }
        }
        session.removeAttribute(SESSION_GUEST_CART_KEY);
    }

    @SuppressWarnings("unchecked")
    private LinkedHashMap<Integer, Integer> readMap(HttpSession session) {
        if (session == null) {
            return new LinkedHashMap<>();
        }
        Object raw = session.getAttribute(SESSION_GUEST_CART_KEY);
        if (raw instanceof Map<?, ?> map) {
            LinkedHashMap<Integer, Integer> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (e.getKey() instanceof Integer k && e.getValue() instanceof Integer v && v > 0) {
                    copy.put(k, v);
                }
            }
            return copy;
        }
        return new LinkedHashMap<>();
    }

    private void saveMap(HttpSession session, LinkedHashMap<Integer, Integer> cart) {
        if (cart.isEmpty()) {
            session.removeAttribute(SESSION_GUEST_CART_KEY);
        } else {
            // Re-set attribute explicitly so Spring Session Redis detects the mutation.
            session.setAttribute(SESSION_GUEST_CART_KEY, new LinkedHashMap<>(cart));
        }
    }
}
