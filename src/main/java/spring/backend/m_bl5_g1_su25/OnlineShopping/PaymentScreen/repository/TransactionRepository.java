package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.TransactionStatus;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Integer> {
    @Query("""
        SELECT t FROM Transaction t
        JOIN t.paymentMethod p
        WHERE (:userId IS NULL OR p.user.user_id = :userId)
          AND (:startDate IS NULL OR t.createdAt >= :startDate)
          AND (:endDate IS NULL OR t.createdAt <= :endDate)
    """)
    Page<Transaction> findByFilters(@Param("userId") Integer userId,
                                    @Param("startDate") LocalDateTime startDate,
                                    @Param("endDate") LocalDateTime endDate,
                                    Pageable pageable);

    @Query("""
        SELECT t FROM Transaction t
        JOIN t.paymentMethod p
        WHERE (:userId IS NULL OR p.user.user_id = :userId)
        ORDER BY t.createdAt DESC
    """)
    List<Transaction> findLatestByUserId(@Param("userId") Integer userId, Pageable pageable);

    @Query("""
        SELECT t FROM Transaction t
        JOIN t.paymentMethod p
        WHERE (:userId IS NULL OR p.user.user_id = :userId)
          AND t.cardNumber = :cardNumber
        ORDER BY t.createdAt DESC
    """)
    List<Transaction> findLatestByUserIdAndCardNumber(@Param("userId") Integer userId,
                                                      @Param("cardNumber") String cardNumber,
                                                      Pageable pageable);

    @Query("""
        SELECT DISTINCT t.cardNumber FROM Transaction t
        JOIN t.paymentMethod p
        WHERE (:userId IS NULL OR p.user.user_id = :userId)
          AND t.cardNumber IS NOT NULL
    """)
    List<String> findCardNumbers(@Param("userId") Integer userId);

    @Query("""
        SELECT t FROM Transaction t
        WHERE t.order.order_id = :orderId
          AND t.status = :status
        ORDER BY t.createdAt DESC
    """)
    List<Transaction> findLatestByOrderIdAndStatus(@Param("orderId") Integer orderId,
                                                   @Param("status") TransactionStatus status,
                                                   Pageable pageable);
}
