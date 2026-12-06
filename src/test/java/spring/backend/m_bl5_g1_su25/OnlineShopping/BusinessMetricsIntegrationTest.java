package spring.backend.m_bl5_g1_su25.OnlineShopping;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** shop.orders.placed, shop.checkout.duration and shop.payment.failures move with real requests. */
class BusinessMetricsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private CartItemService cartItemService;

    @Test
    void successfulCheckoutCountsOrderAndRecordsDuration() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("metrics_ok", "Secret@123");
        Product product = createProduct("Metrics Item", new BigDecimal("100000.00"), 10);
        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);
        double ordersBefore = ordersCreated("CASH_ON_DELIVERY");
        long successBefore = checkoutCount("success");

        checkout(customer).andExpect(status().is3xxRedirection());

        assertThat(ordersCreated("CASH_ON_DELIVERY")).isEqualTo(ordersBefore + 1);
        assertThat(checkoutCount("success")).isEqualTo(successBefore + 1);
    }

    @Test
    void outOfStockCheckoutIsTimedAsFailureWithoutCountingAnOrder() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("metrics_oos", "Secret@123");
        Product product = createProduct("Metrics Scarce Item", new BigDecimal("100000.00"), 1);
        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);
        transactionTemplate.executeWithoutResult(status ->
                productRepository.deductStock(product.getProduct_id(), 1));
        double ordersBefore = ordersCreated("CASH_ON_DELIVERY");
        long outOfStockBefore = checkoutCount("out_of_stock");

        checkout(customer).andExpect(status().is3xxRedirection());

        assertThat(checkoutCount("out_of_stock")).isEqualTo(outOfStockBefore + 1);
        assertThat(ordersCreated("CASH_ON_DELIVERY")).isEqualTo(ordersBefore);
    }

    @Test
    void rejectedPaymentIsCountedAsFailure() throws Exception {
        User customer = createCustomerUser("metrics_pay", "Secret@123");
        double failuresBefore = paymentFailures("not_found");

        mockMvc.perform(post("/payment/process")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("orderId", "987654321")
                        .param("cardNumber", "4111111111111111"))
                .andExpect(status().isNotFound());

        assertThat(paymentFailures("not_found")).isEqualTo(failuresBefore + 1);
    }

    private org.springframework.test.web.servlet.ResultActions checkout(User customer) throws Exception {
        return mockMvc.perform(post("/checkout/create")
                .with(user(CustomUserDetails.from(customer)))
                .with(csrf())
                .param("name", "Metrics Customer")
                .param("email", customer.getEmail())
                .param("phone", "0907777777")
                .param("province", "01")
                .param("ward", "00001")
                .param("address", "1 Metrics Street")
                .param("paymentType", "CASH_ON_DELIVERY"));
    }

    private double ordersCreated(String paymentType) {
        Counter counter = meterRegistry.find("shop.orders.placed").tag("payment_type", paymentType).counter();
        return counter == null ? 0 : counter.count();
    }

    private long checkoutCount(String outcome) {
        Timer timer = meterRegistry.find("shop.checkout.duration").tag("outcome", outcome).timer();
        return timer == null ? 0 : timer.count();
    }

    private double paymentFailures(String reason) {
        Counter counter = meterRegistry.find("shop.payment.failures").tag("reason", reason).counter();
        return counter == null ? 0 : counter.count();
    }
}
