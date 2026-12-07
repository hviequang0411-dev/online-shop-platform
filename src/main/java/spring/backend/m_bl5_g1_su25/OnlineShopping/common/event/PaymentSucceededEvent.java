package spring.backend.m_bl5_g1_su25.OnlineShopping.common.event;

import java.math.BigDecimal;

public record PaymentSucceededEvent(
        Integer orderId,
        String recipientEmail,
        String recipientName,
        BigDecimal amount,
        String gateway) {}
