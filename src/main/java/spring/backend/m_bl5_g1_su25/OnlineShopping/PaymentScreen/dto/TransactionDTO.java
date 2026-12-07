package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto;

import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionDTO {
    Integer orderId;
    Integer paymentMethodId;
    BigDecimal amount;
    String gateway;
    String gatewayTxnRef;
    String responseCode;
}
