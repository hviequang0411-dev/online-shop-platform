package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderStatusHistory;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.InvalidOrderStateException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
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

    private Integer createPendingOrderForCustomer(User customer, Product product, int qty, PaymentType paymentType) {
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
        request.setPaymentType(paymentType);
        return orderService.checkout(request);
    }

    @Test
    void customerBCannotViewPayOrModifyCustomerAOrder() throws Exception {
        User customerA = createCustomerUser("idor_a", "Secret@123");
        User customerB = createCustomerUser("idor_b", "Secret@123");
        Product product = createProduct("IDOR Test Product", new BigDecimal("250000.00"), 10);

        Integer orderId = createPendingOrderForCustomer(customerA, product, 2, PaymentType.CASH_ON_DELIVERY);

        mockMvc.perform(get("/order/order-list/" + orderId)
                        .with(user(CustomUserDetails.from(customerB))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/payment")
                        .param("orderId", String.valueOf(orderId))
                        .with(user(CustomUserDetails.from(customerB))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerB)))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().isForbidden());
        assertEquals(OrderStatus.PENDING, orderRepository.findById(orderId).orElseThrow().getStatus());
    }

    @Test
    void customerCanOnlyCancelOwnPendingOrderAndConfirmOrReturnDeliveredOrder() throws Exception {
        User customerA = createCustomerUser("owner_a", "Secret@123");
        User staff = createStaffUser("owner_staff", "Secret@123");
        Product product = createProduct("Cancel Restore Product", new BigDecimal("150000.00"), 10);

        Integer orderId = createPendingOrderForCustomer(customerA, product, 3, PaymentType.CASH_ON_DELIVERY);
        assertEquals(7, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        // Customer cannot move own order to staff-only states or complete while PENDING
        for (String forbidden : List.of("CONFIRMED", "SHIPPING", "DELIVERED", "RETURNED", "REFUNDED")) {
            mockMvc.perform(post("/order/" + orderId + "/status")
                            .with(user(CustomUserDetails.from(customerA)))
                            .with(csrf())
                            .param("status", forbidden))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerA)))
                        .with(csrf())
                        .param("status", "COMPLETED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        assertEquals(OrderStatus.PENDING, orderRepository.findById(orderId).orElseThrow().getStatus());

        // Customer cancels own PENDING order -> stock restored once
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerA)))
                        .with(csrf())
                        .param("status", "CANCELLED")
                        .param("note", "Đổi ý"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/order/order-list?result=success"));

        Order cancelledOrder = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.CANCELLED, cancelledOrder.getStatus());
        assertEquals(PaymentStatus.UNPAID, cancelledOrder.getPaymentStatus());
        assertEquals(10, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        // Cancelling an already CANCELLED order is rejected and leaves stock unchanged
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customerA)))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/order/order-list?result=fail"))
                .andExpect(flash().attributeExists("error"));
        assertEquals(10, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        // Customer can confirm COMPLETED once DELIVERED
        Integer order2Id = createPendingOrderForCustomer(customerA, product, 2, PaymentType.CASH_ON_DELIVERY);
        CustomUserDetails staffActor = CustomUserDetails.from(staff);
        orderService.changeOrderStatus(order2Id, OrderStatus.CONFIRMED, staffActor);
        orderService.changeOrderStatus(order2Id, OrderStatus.SHIPPING, staffActor);
        orderService.changeOrderStatus(order2Id, OrderStatus.DELIVERED, staffActor);

        Order deliveredCod = orderRepository.findById(order2Id).orElseThrow();
        assertEquals(PaymentStatus.PAID, deliveredCod.getPaymentStatus());
        assertNotNull(deliveredCod.getPaidAt());

        mockMvc.perform(post("/order/" + order2Id + "/status")
                        .with(user(CustomUserDetails.from(customerA)))
                        .with(csrf())
                        .param("status", "COMPLETED")
                        .param("redirectTo", "detail"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/order/order-list/" + order2Id + "?result=success"));

        assertEquals(OrderStatus.COMPLETED, orderRepository.findById(order2Id).orElseThrow().getStatus());
        List<OrderStatusHistory> history = orderService.getStatusHistory(order2Id);
        assertEquals(
                List.of(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.SHIPPING, OrderStatus.DELIVERED, OrderStatus.COMPLETED),
                history.stream().map(OrderStatusHistory::getToStatus).toList());
    }

    @Test
    void staffTransitionsFollowStateMachineReturnRefundAndSystemCancel() throws Exception {
        User customer = createCustomerUser("sm_cust", "Secret@123");
        User staff = createStaffUser("sm_staff", "Secret@123");
        Product product = createProduct("State Machine Product", new BigDecimal("300000.00"), 10);

        Integer orderId = createPendingOrderForCustomer(customer, product, 3, PaymentType.CREDIT_CARD);
        assertEquals(7, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        // Online payment marks PAID idempotently
        orderService.markPaid(orderId);
        LocalDateTime paidAtFirst = orderRepository.findById(orderId).orElseThrow().getPaidAt();
        assertNotNull(paidAtFirst);
        orderService.markPaid(orderId);
        assertEquals(paidAtFirst, orderRepository.findById(orderId).orElseThrow().getPaidAt());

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

        // PENDING -> CONFIRMED -> SHIPPING -> DELIVERED
        mockMvc.perform(post("/staff/orders/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("status", "CONFIRMED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("success"));
        mockMvc.perform(post("/staff/orders/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("status", "SHIPPING"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("success"));

        // Customer cannot cancel once order is SHIPPING
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        assertEquals(OrderStatus.SHIPPING, orderRepository.findById(orderId).orElseThrow().getStatus());

        mockMvc.perform(post("/staff/orders/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("status", "DELIVERED")
                        .param("redirectTo", "detail"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/staff/orders/detail/" + orderId));

        // Timeline appears in order summary UI
        mockMvc.perform(get("/order/order-list/" + orderId)
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tiến trình đơn hàng")))
                .andExpect(content().string(containsString("Đã thanh toán")));

        // Customer requests return: DELIVERED -> RETURN_REQUESTED
        mockMvc.perform(post("/order/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("status", "RETURN_REQUESTED")
                        .param("note", "Sản phẩm trầy xước"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("success"));

        // Staff approves return: RETURN_REQUESTED -> RETURNED (restores stock once, PaymentStatus -> REFUND_PENDING)
        mockMvc.perform(post("/staff/orders/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("status", "RETURNED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("success"));

        Order returnedOrder = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.RETURNED, returnedOrder.getStatus());
        assertEquals(PaymentStatus.REFUND_PENDING, returnedOrder.getPaymentStatus());
        assertEquals(10, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        // Staff completes refund: RETURNED -> REFUNDED (PaymentStatus -> REFUNDED, stock NOT restored twice)
        mockMvc.perform(post("/staff/orders/" + orderId + "/status")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("status", "REFUNDED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("success"));

        Order refundedOrder = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.REFUNDED, refundedOrder.getStatus());
        assertEquals(PaymentStatus.REFUNDED, refundedOrder.getPaymentStatus());
        assertEquals(10, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        // Paid CONFIRMED order cancelled by system -> CANCELLED + REFUND_PENDING + system actor
        Integer paidConfirmedOrder = createPendingOrderForCustomer(customer, product, 2, PaymentType.CREDIT_CARD);
        orderService.markPaid(paidConfirmedOrder);
        orderService.changeOrderStatus(paidConfirmedOrder, OrderStatus.CONFIRMED, CustomUserDetails.from(staff));
        orderService.changeOrderStatusBySystem(paidConfirmedOrder, OrderStatus.CANCELLED, "Hủy theo yêu cầu");

        Order cancelledPaid = orderRepository.findById(paidConfirmedOrder).orElseThrow();
        assertEquals(OrderStatus.CANCELLED, cancelledPaid.getStatus());
        assertEquals(PaymentStatus.REFUND_PENDING, cancelledPaid.getPaymentStatus());
        assertEquals(10, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());
        List<OrderStatusHistory> paidHistory = orderService.getStatusHistory(paidConfirmedOrder);
        OrderStatusHistory last = paidHistory.get(paidHistory.size() - 1);
        assertNull(last.getChangedBy());
        assertEquals("Hệ thống", last.getChangedByName());
    }

    @Test
    void concurrentCancellationRestoresStockOnlyOnce() throws Exception {
        User customer = createCustomerUser("conc_cancel", "Secret@123");
        Product product = createProduct("Concurrent Cancel Item", new BigDecimal("100000.00"), 10);
        Integer orderId = createPendingOrderForCustomer(customer, product, 4, PaymentType.CASH_ON_DELIVERY);
        assertEquals(6, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());

        CustomUserDetails actor = CustomUserDetails.from(customer);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger success = new AtomicInteger(0);
        AtomicInteger invalidState = new AtomicInteger(0);

        for (int i = 0; i < 2; i++) {
            pool.submit(() -> {
                try {
                    ready.countDown();
                    start.await(10, TimeUnit.SECONDS);
                    orderService.changeOrderStatus(orderId, OrderStatus.CANCELLED, actor, "Hủy đồng thời");
                    success.incrementAndGet();
                } catch (InvalidOrderStateException ex) {
                    invalidState.incrementAndGet();
                } catch (Exception ignored) {
                } finally {
                    done.countDown();
                }
            });
        }

        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        assertTrue(done.await(20, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(1, success.get());
        assertEquals(1, invalidState.get());
        assertEquals(10, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());
    }
}
