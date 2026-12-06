package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.VoucherType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@FieldDefaults(level = AccessLevel.PRIVATE)
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "voucher")
public class Voucher {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "voucher_id")
    Integer voucherId;

    @Column(nullable = false, length = 50, unique = true)
    String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    VoucherType type;

    @Column(nullable = false, precision = 15, scale = 2)
    BigDecimal value;

    @Column(name = "max_discount", precision = 15, scale = 2)
    BigDecimal maxDiscount;

    @Builder.Default
    @Column(name = "min_order_amount", nullable = false, precision = 15, scale = 2)
    BigDecimal minOrderAmount = BigDecimal.ZERO;

    @Column(name = "usage_limit")
    Integer usageLimit;

    @Builder.Default
    @Column(name = "per_user_limit", nullable = false)
    Integer perUserLimit = 1;

    @Builder.Default
    @Column(name = "used_count", nullable = false)
    Integer usedCount = 0;

    @Column(name = "starts_at")
    LocalDateTime startsAt;

    @Column(name = "expires_at")
    LocalDateTime expiresAt;

    @Builder.Default
    @Column(nullable = false)
    Boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    LocalDateTime createdAt;
}
