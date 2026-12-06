package spring.backend.m_bl5_g1_su25.OnlineShopping.common.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.EmptyCartException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.OutOfStockException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;

/**
 * Business metrics exported at /actuator/prometheus:
 * <ul>
 *   <li>{@code shop_orders_placed_total{payment_type}}</li>
 *   <li>{@code shop_checkout_duration_seconds{outcome}} (histogram; outcome = success, out_of_stock,
 *       empty_cart, rejected, error)</li>
 *   <li>{@code shop_payment_failures_total{reason}} (reason = rejected, not_found, forbidden, error)</li>
 * </ul>
 */
@Component
public class ShopMetrics {

    // Not "shop.orders.created": Prometheus reserves the _created suffix and would export shop_orders_total.
    static final String ORDERS_PLACED = "shop.orders.placed";
    static final String CHECKOUT_DURATION = "shop.checkout.duration";
    static final String PAYMENT_FAILURES = "shop.payment.failures";

    private final MeterRegistry registry;

    public ShopMetrics(MeterRegistry registry) {
        this.registry = registry;
        // Register the known series up front so dashboards show 0 instead of "no data".
        for (PaymentType type : PaymentType.values()) {
            ordersCreatedCounter(type.name());
        }
    }

    public Timer.Sample startCheckout() {
        return Timer.start(registry);
    }

    public void checkoutSucceeded(Timer.Sample sample, PaymentType paymentType) {
        stopCheckout(sample, "success");
        ordersCreatedCounter(paymentType != null ? paymentType.name() : "UNKNOWN").increment();
    }

    public void checkoutFailed(Timer.Sample sample, Throwable cause) {
        String outcome;
        if (cause instanceof OutOfStockException) {
            outcome = "out_of_stock";
        } else if (cause instanceof EmptyCartException) {
            outcome = "empty_cart";
        } else if (cause instanceof BusinessException || cause instanceof ResourceNotFoundException) {
            outcome = "rejected";
        } else {
            outcome = "error";
        }
        stopCheckout(sample, outcome);
    }

    public void paymentFailed(Throwable cause) {
        String reason;
        if (cause instanceof BusinessException) {
            reason = "rejected";
        } else if (cause instanceof ResourceNotFoundException) {
            reason = "not_found";
        } else if (cause instanceof AccessDeniedException) {
            reason = "forbidden";
        } else {
            reason = "error";
        }
        Counter.builder(PAYMENT_FAILURES)
                .description("Payment attempts that did not succeed")
                .tag("reason", reason)
                .register(registry)
                .increment();
    }

    private void stopCheckout(Timer.Sample sample, String outcome) {
        sample.stop(Timer.builder(CHECKOUT_DURATION)
                .description("Time to place an order, from submit to response")
                .tag("outcome", outcome)
                .register(registry));
    }

    private Counter ordersCreatedCounter(String paymentType) {
        return Counter.builder(ORDERS_PLACED)
                .description("Orders successfully placed")
                .tag("payment_type", paymentType)
                .register(registry);
    }
}
