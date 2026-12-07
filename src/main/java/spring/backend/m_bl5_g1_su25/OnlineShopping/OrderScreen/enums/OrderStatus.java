package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums;

import java.util.List;
import java.util.Map;

/**
 * Order lifecycle: PENDING -> CONFIRMED -> SHIPPING -> DELIVERED -> COMPLETED, with CANCELLED from
 * PENDING/CONFIRMED and the return branch DELIVERED -> RETURN_REQUESTED -> RETURNED -> REFUNDED
 * (or back to COMPLETED when a return is rejected).
 */
public enum OrderStatus {
    PENDING("Chờ xác nhận"),
    CONFIRMED("Đã xác nhận"),
    SHIPPING("Đang giao"),
    DELIVERED("Đã giao"),
    COMPLETED("Hoàn thành"),
    CANCELLED("Đã hủy"),
    RETURN_REQUESTED("Yêu cầu trả hàng"),
    RETURNED("Đã trả hàng"),
    REFUNDED("Đã hoàn tiền");

    private static final Map<OrderStatus, List<OrderStatus>> TRANSITIONS = Map.of(
            PENDING, List.of(CONFIRMED, CANCELLED),
            CONFIRMED, List.of(SHIPPING, CANCELLED),
            SHIPPING, List.of(DELIVERED),
            DELIVERED, List.of(COMPLETED, RETURN_REQUESTED),
            RETURN_REQUESTED, List.of(RETURNED, COMPLETED),
            RETURNED, List.of(REFUNDED),
            COMPLETED, List.of(),
            CANCELLED, List.of(),
            REFUNDED, List.of());

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public List<OrderStatus> nextStatuses() {
        return TRANSITIONS.get(this);
    }

    public boolean canMoveTo(OrderStatus next) {
        return next != null && TRANSITIONS.get(this).contains(next);
    }

    public boolean restoresStock() {
        return this == CANCELLED || this == RETURNED;
    }
}
