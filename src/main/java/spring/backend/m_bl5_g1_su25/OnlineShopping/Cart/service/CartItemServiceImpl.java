package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.repository.CartItemRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CartItemServiceImpl implements CartItemService {
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    @Override
    public Page<CartItem> getCartByUserPaging(Integer userId, Pageable pageable) {
        return cartItemRepository.findByUser_UserId(userId, pageable);
    }

    @Override
    public List<CartItem> getCartByUser(Integer userId) {
        return cartItemRepository.findByUser_UserId(userId);
    }

    @Override
    public BigDecimal getCartTotalPrice(Integer userId) {
        return cartItemRepository.findByUser_UserId(userId)
                .stream()
                .map(item -> item.getProduct().getEffectivePrice()
                        .setScale(2, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(item.getQuantity()))
                        .setScale(2, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), BigDecimal::add);
    }

    @Override
    @Transactional
    public CartItem addToCart(Integer userId, Integer productId, Integer quantity) {
        requirePositive(quantity);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        // Check if product already exists in cart
        CartItem existingItem = cartItemRepository.findByUser_UserIdAndProduct_ProductId(userId, productId);

        int totalQuantity = quantity;
        if (existingItem != null) {
            totalQuantity += existingItem.getQuantity();
        }

        if (product.getQuantity() < totalQuantity) {
            throw new RuntimeException("Not enough stock for product: " + product.getName());
        }

        if (existingItem != null) {
            existingItem.setQuantity(totalQuantity);
            return cartItemRepository.save(existingItem);
        }

        CartItem newItem = CartItem.builder()
                .user(user)
                .product(product)
                .quantity(quantity)
                .build();
        return cartItemRepository.save(newItem);
    }

    @Override
    @Transactional
    public CartItem updateCartItem(Integer userId, Integer cartItemId, Integer quantity) {
        CartItem item = cartItemRepository.findById(cartItemId)
                .orElseThrow(() -> new RuntimeException("Cart item not found"));
        if (!item.getUser().getUser_id().equals(userId)) {
            throw new AccessDeniedException("Bạn không có quyền chỉnh sửa sản phẩm trong giỏ hàng này");
        }
        requirePositive(quantity);
        Integer stock = item.getProduct().getQuantity();
        if (stock == null || stock < quantity) {
            throw new BusinessException("Sản phẩm '" + item.getProduct().getName() + "' không đủ tồn kho");
        }
        item.setQuantity(quantity);
        return cartItemRepository.save(item);
    }

    @Override
    @Transactional
    public void deleteCartItem(Integer userId, Integer cartItemId) {
        CartItem item = cartItemRepository.findById(cartItemId)
                .orElseThrow(() -> new RuntimeException("Cart item not found"));
        if (!item.getUser().getUser_id().equals(userId)) {
            throw new AccessDeniedException("Bạn không có quyền xóa sản phẩm trong giỏ hàng này");
        }
        cartItemRepository.delete(item);
    }

    private static void requirePositive(Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new BusinessException("Số lượng sản phẩm phải lớn hơn 0");
        }
    }

    @Override
    public int getCartItemCount(Integer userId) {
        Integer totalQuantity = cartItemRepository.sumQuantityByUserId(userId);
        return totalQuantity != null ? totalQuantity : 0;
    }

    @Override
    @Transactional
    public void mergeGuestCart(Integer userId, Map<Integer, Integer> guestItems) {
        if (guestItems == null || guestItems.isEmpty()) {
            return;
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User not found"));
        guestItems.forEach((productId, quantity) -> {
            if (quantity == null || quantity <= 0) {
                return;
            }
            Product product = productRepository.findById(productId).orElse(null);
            if (product == null || product.getQuantity() == null || product.getQuantity() <= 0) {
                return;
            }
            CartItem existing = cartItemRepository.findByUser_UserIdAndProduct_ProductId(userId, productId);
            int current = existing != null ? existing.getQuantity() : 0;
            int merged = Math.min(current + quantity, product.getQuantity());
            if (existing != null) {
                existing.setQuantity(merged);
                cartItemRepository.save(existing);
            } else {
                cartItemRepository.save(CartItem.builder().user(user).product(product).quantity(merged).build());
            }
        });
    }
}
