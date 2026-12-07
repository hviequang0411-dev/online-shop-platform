package spring.backend.m_bl5_g1_su25.OnlineShopping;

import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.entity.EmailVerificationToken;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.repository.EmailVerificationTokenRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.AuthRateLimitFilter;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.OutOfStockException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.OutboxEvent;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.OutboxEventRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.OutboxRelay;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.OutboxStatus;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OutboxAndEmailVerificationIntegrationTest extends AbstractIntegrationTest {

    @Autowired private OrderService orderService;
    @Autowired private CartItemService cartItemService;
    @Autowired private OutboxEventRepository outboxEventRepository;
    @Autowired private OutboxRelay outboxRelay;
    @Autowired private EmailVerificationTokenRepository emailVerificationTokenRepository;
    @Autowired private AuthRateLimitFilter authRateLimitFilter;

    @BeforeEach
    void resetMocksAndRateLimit() {
        outboxEventRepository.deleteAll();
        reset(javaMailSender);
        authRateLimitFilter.resetBuckets();
    }

    @Test
    void rolledBackCheckoutLeavesZeroOutboxRowsAndRelayProcessesOrderPlacedOnce() {
        ensureLocationData();
        User customer = createCustomerUser("outbox_cust", "Secret@123");
        Product scarce = createProduct("Outbox Scarce", new BigDecimal("250000.00"), 1);

        // Simulate out-of-stock between add-to-cart and checkout
        cartItemService.addToCart(customer.getUser_id(), scarce.getProduct_id(), 1);
        transactionTemplate.executeWithoutResult(s -> productRepository.deductStock(scarce.getProduct_id(), 1));

        long countBefore = outboxEventRepository.count();
        OrderRequest failedReq = buildOrderRequest(customer);
        assertThrows(OutOfStockException.class, () -> orderService.checkout(failedReq));
        assertEquals(countBefore, outboxEventRepository.count(), "Rolled-back tx must leave zero outbox rows");
        verify(javaMailSender, never()).send(any(MimeMessage.class));

        // Now restore stock and perform valid checkout
        Product available = createProduct("Outbox Ok", new BigDecimal("300000.00"), 5);
        cartItemService.deleteCartItem(customer.getUser_id(),
                cartItemService.getCartByUser(customer.getUser_id()).get(0).getCart_item_id());
        cartItemService.addToCart(customer.getUser_id(), available.getProduct_id(), 1);

        Integer orderId = orderService.checkout(buildOrderRequest(customer));
        List<OutboxEvent> orderEvents = outboxEventRepository.findAll().stream()
                .filter(e -> e.getAggregateId().equals(String.valueOf(orderId)))
                .toList();
        assertEquals(1, orderEvents.size());
        assertEquals("ORDER_PLACED", orderEvents.get(0).getEventType());
        assertEquals(OutboxStatus.PENDING, orderEvents.get(0).getStatus());

        // Relay twice -> sent and processed exactly once
        outboxRelay.relayPendingEvents();
        outboxRelay.relayPendingEvents();

        OutboxEvent processed = outboxEventRepository.findById(orderEvents.get(0).getOutboxId()).orElseThrow();
        assertEquals(OutboxStatus.PROCESSED, processed.getStatus());
        assertNotNull(processed.getProcessedAt());
        verify(javaMailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    void signupRequiresEmailVerificationBeforeSigninAndResendIsRateLimited() throws Exception {
        String username = "verify_cust";
        String email = "verify_cust@test.local";

        mockMvc.perform(post("/authority/signup")
                        .with(csrf())
                        .param("username", username)
                        .param("password", "Secret@123")
                        .param("email", email)
                        .param("phoneNumber", "0903334455")
                        .param("firstname", "An")
                        .param("lastname", "Nguyen"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authority/signin?registered"));

        User user = userRepository.findByUsername(username).orElseThrow();
        assertEquals(UserStatus.PENDING_VERIFICATION, user.getStatus());

        // Login blocked while unverified
        mockMvc.perform(post("/authority/signin")
                        .with(csrf())
                        .with(fromIp("10.50.0.1"))
                        .param("username", username)
                        .param("password", "Secret@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authority/signin?disabled"));

        // Verify token activates account and cannot be reused
        EmailVerificationToken token = emailVerificationTokenRepository.findAll().stream()
                .filter(t -> t.getUser().getUser_id().equals(user.getUser_id()) && !t.isUsed())
                .findFirst().orElseThrow();

        mockMvc.perform(get("/authority/verify-email").param("token", token.getToken()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authority/signin?verified"));

        assertEquals(UserStatus.ACTIVE, userRepository.findById(user.getUser_id()).orElseThrow().getStatus());

        mockMvc.perform(get("/authority/verify-email").param("token", token.getToken()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authority/signin?verifyError"));

        // Now login succeeds
        mockMvc.perform(post("/authority/signin")
                        .with(csrf())
                        .with(fromIp("10.50.0.2"))
                        .param("username", username)
                        .param("password", "Secret@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/guest"));

        // Resend verification is rate limited after 5 POSTs per minute
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/authority/resend-verification")
                            .with(csrf())
                            .with(fromIp("10.50.0.9"))
                            .param("email", email))
                    .andExpect(status().is3xxRedirection());
        }
        mockMvc.perform(post("/authority/resend-verification")
                        .with(csrf())
                        .with(fromIp("10.50.0.9"))
                        .param("email", email))
                .andExpect(status().isTooManyRequests());
    }

    private OrderRequest buildOrderRequest(User customer) {
        OrderRequest req = new OrderRequest();
        req.setUserId(customer.getUser_id());
        req.setName("Outbox Customer");
        req.setEmail(customer.getEmail());
        req.setPhone("0907771122");
        req.setProvince("01");
        req.setWard("00001");
        req.setAddress("55 Nguyen Du");
        req.setPaymentType(PaymentType.CASH_ON_DELIVERY);
        return req;
    }

    private static RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
