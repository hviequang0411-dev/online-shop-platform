package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.InvalidOrderStateException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrderIdorAndStateMachineIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CartItemService cartItemService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    private Integer createPendingOrderForCustomer(User customer, Product product, int qty) {
        ensureLocationData();
        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), qty);
        OrderRequest request = new OrderRequest();
        request.setUserId(customer.getUser_id());
        request.setName("Nguyen Van A");
        request.setEmail(customer.getEmail());
        request.setPhone("0901234567");
        request.setProvince("01");
        request.setWard("00001");
        request.setAddress("123 Nguyen Trai");
        request.setPaymentType(PaymentType.CASH_ON_DELIVERY);
        return orderService.checkout(request);
    }

    @Test
    void customerBCannotViewPayOrModifyCustomerAOrder() throws Exception {
        User customerA = createCustomerUser("idor_a", "Secret@123");
        User customerB = createCustomerUser("idor_b", "Secret@123");
        Product product = createProduct("IDOR Test Product", new BigDecimal("250000.00"), 10);

        Integer orderId = createPendingOrderForCustomer(customerA, product, 2);

        // Customer B tries to view Customer A's order summary -> 403
        mockMvc.perform(get("/order/order-list/" + orderId)
                        .with(user(CustomUserDetails.from(customerB))))
                .andExpect(status().isForbidden());

        // Customer B tries to access payment page for Customer A's order -> 403
        mockMvc.perform(get("/payment")
                        .param("orderId", String.valueOf(orderId))
                        .with(user(CustomUserDetails.from(customerB))))
                .andExpect(status().isForbidden());

        // Customer B tries to cancel Customer A's order -> 403 and status remains PENDING
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerB)))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().isForbidden());
        assertEquals(OrderStatus.PENDING, orderRepository.findById(orderId).orElseThrow().getStatus());
    }

    @Test
    void customerCanOnlyCancelOwnPendingOrderAndCannotSelfDeliver() throws Exception {
        User customerA = createCustomerUser("owner_a", "Secret@123");
        Product product = createProduct("Cancel Restore Product", new BigDecimal("150000.00"), 10);

        Integer orderId = createPendingOrderForCustomer(customerA, product, 3);
        assertEquals(7, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        // Customer cannot transition own order to PROCESSING or DELIVERED
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerA)))
                        .with(csrf())
                        .param("status", "DELIVERED"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerA)))
                        .with(csrf())
                        .param("status", "PROCESSING"))
                .andExpect(status().isForbidden());
        assertEquals(OrderStatus.PENDING, orderRepository.findById(orderId).orElseThrow().getStatus());

        // Customer can cancel own PENDING order and stock is restored
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerA)))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/order/order-list?result=success"));

        Order cancelledOrder = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.CANCELLED, cancelledOrder.getStatus());
        assertEquals(10, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        // Cancelling an already CANCELLED order is rejected by state machine
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerA)))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/order/order-list?result=fail"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    void staffTransitionsFollowStateMachineAndRejectInvalidJumps() throws Exception {
        User customer = createCustomerUser("sm_cust", "Secret@123");
        User staff = createStaffUser("sm_staff", "Secret@123");
        Product product = createProduct("State Machine Product", new BigDecimal("300000.00"), 10);

        Integer orderId = createPendingOrderForCustomer(customer, product, 1);

        // Invalid jump: PENDING -> DELIVERED
        assertThrows(InvalidOrderStateException.class,
                () -> orderService.changeOrderStatus(orderId, OrderStatus.DELIVERED, CustomUserDetails.from(staff)));
        mockMvc.perform(post("/staff/orders/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("status", "DELIVERED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        assertEquals(OrderStatus.PENDING, orderRepository.findById(orderId).orElseThrow().getStatus());

        // Valid: PENDING -> PROCESSING
        mockMvc.perform(post("/staff/orders/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("status", "PROCESSING"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("success"));
        assertEquals(OrderStatus.PROCESSING, orderRepository.findById(orderId).orElseThrow().getStatus());

        // Customer cannot cancel once order is PROCESSING
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        assertEquals(OrderStatus.PROCESSING, orderRepository.findById(orderId).orElseThrow().getStatus());

        // Valid: PROCESSING -> DELIVERED
        mockMvc.perform(post("/staff/orders/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("status", "DELIVERED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("success"));
        assertEquals(OrderStatus.DELIVERED, orderRepository.findById(orderId).orElseThrow().getStatus());

        // Terminal state: DELIVERED -> CANCELLED must fail
        assertThrows(InvalidOrderStateException.class,
                () -> orderService.changeOrderStatus(orderId, OrderStatus.CANCELLED, CustomUserDetails.from(staff)));
        assertEquals(OrderStatus.DELIVERED, orderRepository.findById(orderId).orElseThrow().getStatus());
    }
}
