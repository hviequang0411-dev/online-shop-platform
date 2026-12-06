package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.service.EmailService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.TransactionDTO;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.TransactionService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Covers the Phase 1 review findings A (seed images), C (payment hardening) and D (reset link). */
class ReviewFixesIntegrationTest extends AbstractIntegrationTest {

    @Autowired private CartItemService cartItemService;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private TransactionService transactionService;
    @Autowired private EmailService emailService;

    @Test
    void seedProductImagesBundledInJarAreServed() throws Exception {
        mockMvc.perform(get("/uploads/sony_wh1000xm5.jpg"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/uploads/does_not_exist.jpg"))
                .andExpect(status().isNotFound());
    }

    @Test
    void passwordResetLinkUsesConfiguredBaseUrl() {
        assertEquals("https://shop.test.local/authority/reset-password?token=abc-123",
                emailService.buildPasswordResetLink("abc-123"));
    }

    @Test
    void orderCanBePaidOnlyOnceWhilePending() {
        User owner = createCustomerUser("pay_once", "Secret@123");
        Integer orderId = placeOrder(owner, createProduct("Pay Once Item", new BigDecimal("120000.00"), 5));
        CustomUserDetails actor = CustomUserDetails.from(owner);

        transactionService.createForUser(card(orderId, null), actor);

        BusinessException second = assertThrows(BusinessException.class,
                () -> transactionService.createForUser(card(orderId, null), actor));
        assertTrue(second.getMessage().contains("đã được thanh toán"));
    }

    @Test
    void cancelledOrderCannotBePaid() {
        User owner = createCustomerUser("pay_cancel", "Secret@123");
        Integer orderId = placeOrder(owner, createProduct("Pay Cancel Item", new BigDecimal("90000.00"), 5));
        CustomUserDetails actor = CustomUserDetails.from(owner);
        orderService.changeOrderStatus(orderId, OrderStatus.CANCELLED, actor);

        assertThrows(BusinessException.class,
                () -> transactionService.createForUser(card(orderId, null), actor));
    }

    @Test
    void paymentRecordOfAnotherOrderIsRejected() {
        User owner = createCustomerUser("pay_mix", "Secret@123");
        Integer orderA = placeOrder(owner, createProduct("Pay Mix A", new BigDecimal("50000.00"), 5));
        Integer orderB = placeOrder(owner, createProduct("Pay Mix B", new BigDecimal("60000.00"), 5));
        Integer paymentOfB = transactionTemplate.execute(s -> {
            Order b = orderRepository.findById(orderB).orElseThrow();
            return b.getPaymentMethod().getPayment_id();
        });

        assertThrows(AccessDeniedException.class,
                () -> transactionService.createForUser(card(orderA, paymentOfB), CustomUserDetails.from(owner)));
    }

    private Integer placeOrder(User customer, Product product) {
        ensureLocationData();
        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);
        OrderRequest request = new OrderRequest();
        request.setUserId(customer.getUser_id());
        request.setName("Nguyen Van B");
        request.setEmail(customer.getEmail());
        request.setPhone("0901234567");
        request.setProvince("01");
        request.setWard("00001");
        request.setAddress("1 Le Loi");
        request.setPaymentType(PaymentType.VNPAY);
        return orderService.checkout(request);
    }

    private TransactionDTO card(Integer orderId, Integer paymentMethodId) {
        TransactionDTO dto = new TransactionDTO();
        dto.setOrderId(orderId);
        dto.setPaymentMethodId(paymentMethodId);
        dto.setGateway("VNPAY");
        dto.setGatewayTxnRef("TEST-" + orderId + "-" + java.util.UUID.randomUUID());
        dto.setResponseCode("00");
        return dto;
    }
}
