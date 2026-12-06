package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface CartItemService {

    Page<CartItem> getCartByUserPaging(Integer userId, Pageable pageable);

    List<CartItem> getCartByUser(Integer userId);

    BigDecimal getCartTotalPrice(Integer userId);

    @Transactional
    CartItem addToCart(Integer userId, Integer productId, Integer quantity);

    @Transactional
    CartItem updateCartItem(Integer userId, Integer cartItemId, Integer quantity);

    @Transactional
    void deleteCartItem(Integer userId, Integer cartItemId);

    int getCartItemCount(Integer userId);

    /**
     * Moves a signed-out visitor's cart (productId -> quantity) into the user's persistent cart: quantities
     * are added to existing lines and capped at current stock; unknown or sold-out products are skipped.
     */
    @Transactional
    void mergeGuestCart(Integer userId, Map<Integer, Integer> guestItems);
}
