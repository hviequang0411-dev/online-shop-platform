package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.TransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "`transaction`")
public class Transaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Integer trans_id;

    @ManyToOne
    @JoinColumn(name = "order_id")
    Order order;

    @ManyToOne
    @JoinColumn(name = "payment_id")
    Payment paymentMethod;

    @Column(precision = 18, scale = 2)
    BigDecimal amount;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    TransactionStatus status = TransactionStatus.PENDING;

    @Column(length = 255)
    String verificationCode;

    // Nullable legacy masked card metadata retained for historical transaction display only.
    @Column(name = "card_last4", length = 4)
    String cardLast4;

    @Column(name = "card_brand", length = 30)
    String cardBrand;

    @Column(name = "gateway", length = 30)
    String gateway;

    @Column(name = "gateway_txn_ref", length = 100, unique = true)
    String gatewayTxnRef;

    @Column(name = "response_code", length = 20)
    String responseCode;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    LocalDateTime createdAt;
}
