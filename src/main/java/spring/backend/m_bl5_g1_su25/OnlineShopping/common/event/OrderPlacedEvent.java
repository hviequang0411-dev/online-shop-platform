package spring.backend.m_bl5_g1_su25.OnlineShopping.common.event;

import java.math.BigDecimal;

public record OrderPlacedEvent(
        Integer orderId,
        Integer userId,
        String recipientEmail,
        String recipientName,
        BigDecimal grandTotal,
        String paymentType) {}
