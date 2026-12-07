package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Integer> {
    @Query("""
        SELECT DISTINCT o FROM Order o
        LEFT JOIN FETCH o.customer
        LEFT JOIN FETCH o.paymentMethod pm
        LEFT JOIN FETCH pm.user
        LEFT JOIN FETCH o.orderDetails od
        LEFT JOIN FETCH od.product
        WHERE o.order_id = :orderId
    """)
    Optional<Order> findByIdWithDetails(@Param("orderId") Integer orderId);

    /** Row lock so concurrent status transitions or payment submissions on one order serialize safely. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o FROM Order o
        JOIN FETCH o.paymentMethod pm
        JOIN FETCH pm.user
        LEFT JOIN FETCH o.customer
        WHERE o.order_id = :orderId
    """)
    Optional<Order> findByIdForUpdate(@Param("orderId") Integer orderId);

    @Query("""
        SELECT o FROM Order o
        WHERE (:status IS NULL OR o.status = :status)
          AND (:startDate IS NULL OR o.createdAt >= :startDate)
          AND (:endDate IS NULL OR o.createdAt <= :endDate)
          AND (
               (o.customer IS NOT NULL AND o.customer.customer_id = :userId)
               OR o.paymentMethod.user.user_id = :userId
          )
    """)
    Page<Order> findOrdersByFilters(
            @Param("userId") Integer userId,
            @Param("status") OrderStatus status,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            Pageable pageable);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.createdAt >= :start AND o.createdAt < :end")
    long countOrdersBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
        SELECT o FROM Order o
        WHERE o.idempotencyKey = :key
          AND (
               (o.customer IS NOT NULL AND o.customer.customer_id = :userId)
               OR o.paymentMethod.user.user_id = :userId
          )
    """)
    Optional<Order> findByUserAndIdempotencyKey(@Param("userId") Integer userId, @Param("key") String key);

    @Query("""
        SELECT o.order_id FROM Order o
        WHERE o.status = :pending
          AND o.paymentStatus = :unpaid
          AND o.paymentMethod.paymentType <> :cod
          AND o.createdAt < :cutoff
    """)
    List<Integer> findExpiredUnpaidOnlineOrderIds(
            @Param("pending") OrderStatus pending,
            @Param("unpaid") PaymentStatus unpaid,
            @Param("cod") PaymentType cod,
            @Param("cutoff") LocalDateTime cutoff);

    @Query(
            value = """
                SELECT o FROM Order o
                LEFT JOIN FETCH o.customer c
                LEFT JOIN FETCH o.paymentMethod pm
                LEFT JOIN FETCH pm.user u
                WHERE (:status IS NULL OR o.status = :status)
                  AND (:paymentStatus IS NULL OR o.paymentStatus = :paymentStatus)
                ORDER BY o.createdAt DESC, o.order_id DESC
            """,
            countQuery = """
                SELECT COUNT(o) FROM Order o
                WHERE (:status IS NULL OR o.status = :status)
                  AND (:paymentStatus IS NULL OR o.paymentStatus = :paymentStatus)
            """)
    Page<Order> findAllForStaff(
            @Param("status") OrderStatus status,
            @Param("paymentStatus") PaymentStatus paymentStatus,
            Pageable pageable);

    @Query("""
        SELECT o FROM Order o
        LEFT JOIN FETCH o.customer c
        LEFT JOIN FETCH c.user cu
        LEFT JOIN FETCH o.paymentMethod pm
        LEFT JOIN FETCH pm.user pu
        WHERE o.createdAt >= :startDate AND o.createdAt <= :endDate
        ORDER BY o.createdAt DESC, o.order_id DESC
    """)
    List<Order> findOrdersInDateRange(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);
}
