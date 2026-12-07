package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.VoucherUsage;

import java.time.LocalDateTime;
import java.util.Optional;

public interface VoucherUsageRepository extends JpaRepository<VoucherUsage, Integer> {

    @Query("""
        SELECT COUNT(vu) FROM VoucherUsage vu
        WHERE vu.voucher.voucherId = :voucherId
          AND vu.user.user_id = :userId
          AND vu.releasedAt IS NULL
    """)
    long countActiveByVoucherAndUser(@Param("voucherId") Integer voucherId, @Param("userId") Integer userId);

    /**
     * Same count as {@link #countActiveByVoucherAndUser}, but as a locking read. Under InnoDB REPEATABLE READ a plain
     * SELECT reads the transaction's snapshot and can miss a usage committed by a concurrent checkout; a locking read
     * always sees the latest committed rows. Call it only after the voucher row is locked (see VoucherService).
     */
    @Query(value = """
        SELECT COUNT(*) FROM voucher_usage
        WHERE voucher_id = :voucherId
          AND user_id = :userId
          AND released_at IS NULL
        FOR SHARE
    """, nativeQuery = true)
    long countActiveByVoucherAndUserLocking(@Param("voucherId") Integer voucherId, @Param("userId") Integer userId);

    @Query("""
        SELECT vu FROM VoucherUsage vu
        WHERE vu.order.order_id = :orderId
          AND vu.releasedAt IS NULL
    """)
    Optional<VoucherUsage> findActiveByOrderId(@Param("orderId") Integer orderId);

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE VoucherUsage vu
        SET vu.releasedAt = :now
        WHERE vu.voucherUsageId = :id
          AND vu.releasedAt IS NULL
    """)
    int markReleased(@Param("id") Integer id, @Param("now") LocalDateTime now);
}
