package spring.backend.m_bl5_g1_su25.OnlineShopping.Review.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.entity.ProductReview;

import java.util.List;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Integer> {

    interface ReviewStatsProjection {
        long getReviewCount();

        double getAvgRating();
    }

    interface StarCountProjection {
        int getRating();

        long getTotal();
    }

    @Query("SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END FROM ProductReview r WHERE r.orderId = :orderId AND r.product.product_id = :productId")
    boolean existsByOrderIdAndProductId(@Param("orderId") Integer orderId, @Param("productId") Integer productId);

    @Query(
            value = """
                SELECT r FROM ProductReview r
                JOIN FETCH r.user u
                WHERE r.product.product_id = :productId
                  AND r.hidden = false
                  AND (:withImagesOnly = false OR (r.imageUrl IS NOT NULL AND r.imageUrl <> ''))
                  AND (:starFilter IS NULL OR r.rating = :starFilter)
                ORDER BY r.createdAt DESC, r.reviewId DESC
            """,
            countQuery = """
                SELECT COUNT(r) FROM ProductReview r
                WHERE r.product.product_id = :productId
                  AND r.hidden = false
                  AND (:withImagesOnly = false OR (r.imageUrl IS NOT NULL AND r.imageUrl <> ''))
                  AND (:starFilter IS NULL OR r.rating = :starFilter)
            """)
    Page<ProductReview> findVisibleByProduct(
            @Param("productId") Integer productId,
            @Param("withImagesOnly") boolean withImagesOnly,
            @Param("starFilter") Integer starFilter,
            Pageable pageable);

    @Query("""
        SELECT COUNT(r) AS reviewCount, COALESCE(AVG(r.rating), 0.0) AS avgRating
        FROM ProductReview r
        WHERE r.product.product_id = :productId AND r.hidden = false
    """)
    ReviewStatsProjection computeVisibleStats(@Param("productId") Integer productId);

    @Query("""
        SELECT r.rating AS rating, COUNT(r) AS total
        FROM ProductReview r
        WHERE r.product.product_id = :productId AND r.hidden = false
        GROUP BY r.rating
    """)
    List<StarCountProjection> countStarsByProduct(@Param("productId") Integer productId);

    @Query("""
        SELECT COUNT(r) FROM ProductReview r
        WHERE r.product.product_id = :productId
          AND r.hidden = false
          AND r.imageUrl IS NOT NULL
          AND r.imageUrl <> ''
    """)
    long countVisibleWithImagesByProduct(@Param("productId") Integer productId);

    @Query(
            value = """
                SELECT r FROM ProductReview r
                JOIN FETCH r.product p
                WHERE r.user.user_id = :userId
                  AND (:starFilter IS NULL OR r.rating = :starFilter)
                  AND (:keyword IS NULL OR :keyword = ''
                       OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                       OR LOWER(r.content) LIKE LOWER(CONCAT('%', :keyword, '%')))
                ORDER BY r.createdAt DESC, r.reviewId DESC
            """,
            countQuery = """
                SELECT COUNT(r) FROM ProductReview r
                JOIN r.product p
                WHERE r.user.user_id = :userId
                  AND (:starFilter IS NULL OR r.rating = :starFilter)
                  AND (:keyword IS NULL OR :keyword = ''
                       OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                       OR LOWER(r.content) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<ProductReview> findMyReviews(
            @Param("userId") Integer userId,
            @Param("starFilter") Integer starFilter,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Query("""
        SELECT od FROM OrderDetail od
        JOIN FETCH od.order o
        JOIN FETCH od.product p
        LEFT JOIN o.customer c
        LEFT JOIN o.paymentMethod pm
        WHERE o.status IN :statuses
          AND ((c IS NOT NULL AND c.customer_id = :userId)
               OR (pm IS NOT NULL AND pm.user.user_id = :userId))
          AND NOT EXISTS (
              SELECT 1 FROM ProductReview r
              WHERE r.orderId = o.order_id AND r.product.product_id = p.product_id
          )
        ORDER BY o.createdAt DESC, od.orderDetailId ASC
    """)
    List<OrderDetail> findUnreviewedDeliveredOrderDetails(
            @Param("userId") Integer userId,
            @Param("statuses") List<OrderStatus> statuses);

    @Query("""
        SELECT o.order_id FROM OrderDetail od
        JOIN od.order o
        LEFT JOIN o.customer c
        LEFT JOIN o.paymentMethod pm
        WHERE od.product.product_id = :productId
          AND o.status IN :statuses
          AND ((c IS NOT NULL AND c.customer_id = :userId)
               OR (pm IS NOT NULL AND pm.user.user_id = :userId))
          AND NOT EXISTS (
              SELECT 1 FROM ProductReview r
              WHERE r.orderId = o.order_id AND r.product.product_id = :productId
          )
        ORDER BY o.createdAt DESC
    """)
    List<Integer> findEligibleOrderIdsForProduct(
            @Param("userId") Integer userId,
            @Param("productId") Integer productId,
            @Param("statuses") List<OrderStatus> statuses);

    @Query(
            value = """
                SELECT r FROM ProductReview r
                JOIN FETCH r.product p
                JOIN FETCH r.user u
                WHERE (:hidden IS NULL OR r.hidden = :hidden)
                  AND (:starFilter IS NULL OR r.rating = :starFilter)
                  AND (:keyword IS NULL OR :keyword = ''
                       OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                       OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                       OR LOWER(r.content) LIKE LOWER(CONCAT('%', :keyword, '%')))
                ORDER BY r.createdAt DESC, r.reviewId DESC
            """,
            countQuery = """
                SELECT COUNT(r) FROM ProductReview r
                JOIN r.product p
                JOIN r.user u
                WHERE (:hidden IS NULL OR r.hidden = :hidden)
                  AND (:starFilter IS NULL OR r.rating = :starFilter)
                  AND (:keyword IS NULL OR :keyword = ''
                       OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                       OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                       OR LOWER(r.content) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<ProductReview> findAllForModeration(
            @Param("hidden") Boolean hidden,
            @Param("starFilter") Integer starFilter,
            @Param("keyword") String keyword,
            Pageable pageable);
}
