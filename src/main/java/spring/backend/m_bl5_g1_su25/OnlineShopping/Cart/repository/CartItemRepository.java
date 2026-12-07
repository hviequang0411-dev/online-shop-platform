package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;

import java.util.Collection;
import java.util.List;

@Repository
public interface CartItemRepository extends JpaRepository<CartItem, Integer> {
    @Query("""
        Select c from CartItem c
        Where c.user.user_id = :user_id
    """)
    Page<CartItem> findByUser_UserId(@Param("user_id") Integer user_id, Pageable pageable);

    @Query("""
        Select c from CartItem c
        Where c.user.user_id = :user_id
    """)
    List<CartItem> findByUser_UserId(@Param("user_id") Integer user_id);

    @Query("""
        Select c from CartItem c
        Where c.user.user_id = :user_id AND c.product.product_id = :product_id
    """)
    CartItem findByUser_UserIdAndProduct_ProductId(@Param("user_id") Integer user_id, @Param("product_id") Integer product_id);

    @Modifying
    @Transactional
    @Query("DELETE FROM CartItem c WHERE c.user.user_id = :userId")
    void clearCartByUser(@Param("userId") Integer userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("DELETE FROM CartItem c WHERE c.user.user_id = :userId AND c.cart_item_id IN :ids")
    void deleteByUserIdAndIds(@Param("userId") Integer userId, @Param("ids") Collection<Integer> ids);

    @Query("SELECT SUM(c.quantity) FROM CartItem c WHERE c.user.user_id = :userId")
    Integer sumQuantityByUserId(@Param("userId") Integer userId);
}
