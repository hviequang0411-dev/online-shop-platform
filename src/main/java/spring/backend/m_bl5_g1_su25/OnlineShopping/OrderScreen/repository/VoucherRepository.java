package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Voucher;

import java.time.LocalDateTime;
import java.util.Optional;

public interface VoucherRepository extends JpaRepository<Voucher, Integer> {

    Optional<Voucher> findByCodeIgnoreCase(String code);

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Voucher v
        SET v.usedCount = v.usedCount + 1
        WHERE v.voucherId = :id
          AND v.active = true
          AND (v.startsAt IS NULL OR v.startsAt <= :now)
          AND (v.expiresAt IS NULL OR v.expiresAt >= :now)
          AND (v.usageLimit IS NULL OR v.usedCount < v.usageLimit)
    """)
    int claimUsage(@Param("id") Integer id, @Param("now") LocalDateTime now);

    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE Voucher v
        SET v.usedCount = CASE WHEN v.usedCount > 0 THEN v.usedCount - 1 ELSE 0 END
        WHERE v.voucherId = :id
    """)
    int decrementUsage(@Param("id") Integer id);
}
