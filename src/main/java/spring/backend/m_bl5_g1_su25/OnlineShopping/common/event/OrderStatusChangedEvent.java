package spring.backend.m_bl5_g1_su25.OnlineShopping.common.event;

public record OrderStatusChangedEvent(
        Integer orderId,
        String recipientEmail,
        String recipientName,
        String fromStatus,
        String toStatus,
        String toStatusLabel,
        String note) {}
