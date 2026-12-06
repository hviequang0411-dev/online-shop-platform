package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums;

/** Payment state of an order, kept apart from its fulfilment status (OrderStatus). */
public enum PaymentStatus {
    UNPAID("Chưa thanh toán"),
    PAID("Đã thanh toán"),
    REFUND_PENDING("Chờ hoàn tiền"),
    REFUNDED("Đã hoàn tiền");

    private final String label;

    PaymentStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
