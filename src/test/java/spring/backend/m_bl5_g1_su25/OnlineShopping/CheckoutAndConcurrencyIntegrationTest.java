package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.OutOfStockException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway.VnPayGateway;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.TransactionService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CheckoutAndConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CartItemService cartItemService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private VnPayGateway vnPayGateway;

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void checkoutUsesAuthenticatedUsersCartNotUserOne() throws Exception {
        ensureLocationData();
        User userOne = ensureUserOneExists();
        User customerB = createCustomerUser("checkout_b", "Secret@123");
        assertNotEquals(1, customerB.getUser_id());

        Product productX = createProduct("UserOne Exclusive Item", new BigDecimal("111000.00"), 10);
        Product productY = createProduct("CustomerB Exclusive Item", new BigDecimal("222000.00"), 10);

        cartItemService.addToCart(userOne.getUser_id(), productX.getProduct_id(), 1);
        cartItemService.addToCart(customerB.getUser_id(), productY.getProduct_id(), 2);

        mockMvc.perform(post("/checkout/create")
                        .with(user(CustomUserDetails.from(customerB)))
                        .with(csrf())
                        .param("name", "Customer B")
                        .param("email", customerB.getEmail())
                        .param("phone", "0908888888")
                        .param("province", "01")
                        .param("ward", "00001")
                        .param("address", "456 Le Loi")
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/order/order-list/*?result=success"));

        Page<Order> orders = orderRepository.findOrdersByFilters(customerB.getUser_id(), null, null, null, PageRequest.of(0, 10));
        assertEquals(1, orders.getTotalElements());
        Order created = orders.getContent().get(0);
        List<OrderDetail> details = orderService.findOrderDetailByOrderId(created.getOrder_id());
        assertEquals(1, details.size());
        assertEquals(productY.getProduct_id(), details.get(0).getProduct().getProduct_id());
        assertEquals(2, details.get(0).getQuantity());

        assertTrue(cartItemService.getCartByUser(customerB.getUser_id()).isEmpty());
        List<CartItem> userOneCart = cartItemService.getCartByUser(userOne.getUser_id());
        assertTrue(userOneCart.stream().anyMatch(ci -> ci.getProduct().getProduct_id().equals(productX.getProduct_id())));
    }

    @Test
    void outOfStockItemTriggersFullRollbackAndRestoresPriorDeductions() {
        ensureLocationData();
        User customer = createCustomerUser("rollback_cust", "Secret@123");
        Product product1 = createProduct("Rollback Product 1", new BigDecimal("100000.00"), 5);
        Product product2 = createProduct("Rollback Product 2", new BigDecimal("200000.00"), 5);

        cartItemService.addToCart(customer.getUser_id(), product1.getProduct_id(), 2);
        cartItemService.addToCart(customer.getUser_id(), product2.getProduct_id(), 3);

        // Simulate stock dropping after item was placed in cart
        product2.setQuantity(1);
        productRepository.save(product2);

        OrderRequest request = new OrderRequest();
        request.setUserId(customer.getUser_id());
        request.setName("Rollback User");
        request.setEmail(customer.getEmail());
        request.setPhone("0901112223");
        request.setProvince("01");
        request.setWard("00001");
        request.setAddress("12 Rollback Street");
        request.setPaymentType(PaymentType.CASH_ON_DELIVERY);

        assertThrows(OutOfStockException.class, () -> orderService.checkout(request));

        // Product 1 stock must remain 5 due to transaction rollback
        assertEquals(5, productRepository.findById(product1.getProduct_id()).orElseThrow().getQuantity());
        assertEquals(1, productRepository.findById(product2.getProduct_id()).orElseThrow().getQuantity());
        assertEquals(0, orderRepository.findOrdersByFilters(customer.getUser_id(), null, null, null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals(2, cartItemService.getCartByUser(customer.getUser_id()).size());
    }

    @Test
    void concurrentCheckoutsCannotOversellStock() throws Exception {
        ensureLocationData();
        User customer1 = createCustomerUser("conc_1", "Secret@123");
        User customer2 = createCustomerUser("conc_2", "Secret@123");
        Product limitedProduct = createProduct("Limited Stock Product", new BigDecimal("500000.00"), 5);

        cartItemService.addToCart(customer1.getUser_id(), limitedProduct.getProduct_id(), 4);
        cartItemService.addToCart(customer2.getUser_id(), limitedProduct.getProduct_id(), 4);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        Runnable task1 = () -> runConcurrentCheckout(customer1, ready, start, done, successCount, failureCount);
        Runnable task2 = () -> runConcurrentCheckout(customer2, ready, start, done, successCount, failureCount);

        pool.submit(task1);
        pool.submit(task2);
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        assertTrue(done.await(20, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(1, successCount.get(), "Exactly one concurrent checkout must succeed");
        assertEquals(1, failureCount.get(), "Exactly one concurrent checkout must fail with insufficient stock");
        assertEquals(1, productRepository.findById(limitedProduct.getProduct_id()).orElseThrow().getQuantity());
    }

    private void runConcurrentCheckout(User customer,
                                       CountDownLatch ready,
                                       CountDownLatch start,
                                       CountDownLatch done,
                                       AtomicInteger successCount,
                                       AtomicInteger failureCount) {
        try {
            ready.countDown();
            start.await(10, TimeUnit.SECONDS);

            OrderRequest req = new OrderRequest();
            req.setUserId(customer.getUser_id());
            req.setName("Concurrent " + customer.getUsername());
            req.setEmail(customer.getEmail());
            req.setPhone("0905556667");
            req.setProvince("01");
            req.setWard("00001");
            req.setAddress("99 Concurrency Ave");
            req.setPaymentType(PaymentType.CASH_ON_DELIVERY);

            orderService.checkout(req);
            successCount.incrementAndGet();
        } catch (Exception ex) {
            failureCount.incrementAndGet();
        } finally {
            done.countDown();
        }
    }

    @Test
    void transactionStoresOnlyCardLast4AndBrandAndDropsCvvColumn() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("card_cust", "Secret@123");
        Product product = createProduct("Card Payment Product", new BigDecimal("300000.00"), 10);

        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);
        OrderRequest req = new OrderRequest();
        req.setUserId(customer.getUser_id());
        req.setName("Card User");
        req.setEmail(customer.getEmail());
        req.setPhone("0907778889");
        req.setProvince("01");
        req.setWard("00001");
        req.setAddress("10 Payment Street");
        req.setPaymentType(PaymentType.VNPAY);

        Integer orderId = orderService.checkout(req);
        Order order = orderRepository.findById(orderId).orElseThrow();
        long amountVnp = order.getGrandTotal().multiply(BigDecimal.valueOf(100)).longValue();

        java.util.Map<String, String> ipnParams = new java.util.TreeMap<>();
        ipnParams.put("vnp_TmnCode", "TESTTMN01");
        ipnParams.put("vnp_Amount", String.valueOf(amountVnp));
        ipnParams.put("vnp_TxnRef", orderId + "-9001");
        ipnParams.put("vnp_TransactionNo", "14009001");
        ipnParams.put("vnp_ResponseCode", "00");
        ipnParams.put("vnp_TransactionStatus", "00");
        String secureHash = vnPayGateway.signParams(ipnParams);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/payment/vnpay/ipn")
                        .param("vnp_TmnCode", ipnParams.get("vnp_TmnCode"))
                        .param("vnp_Amount", ipnParams.get("vnp_Amount"))
                        .param("vnp_TxnRef", ipnParams.get("vnp_TxnRef"))
                        .param("vnp_TransactionNo", ipnParams.get("vnp_TransactionNo"))
                        .param("vnp_ResponseCode", ipnParams.get("vnp_ResponseCode"))
                        .param("vnp_TransactionStatus", ipnParams.get("vnp_TransactionStatus"))
                        .param("vnp_SecureHash", secureHash))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.RspCode").value("00"));

        Transaction savedTrans = transactionService.findLatestSuccessByOrderId(orderId).orElseThrow();
        assertEquals("VNPAY", savedTrans.getGateway());
        assertEquals("00", savedTrans.getResponseCode());
        assertEquals(0, order.getGrandTotal().compareTo(savedTrans.getAmount()));

        List<String> transactionColumns = jdbcTemplate.queryForList(
                "SELECT LOWER(COLUMN_NAME) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'transaction'",
                String.class
        );
        assertFalse(transactionColumns.contains("cvv"), "cvv column must not exist in transaction table");
        assertFalse(transactionColumns.contains("card_number"), "card_number column must not exist in transaction table");
        assertFalse(transactionColumns.contains("card_full_name"), "card_full_name must be dropped in V12");
        assertFalse(transactionColumns.contains("expiry_month"), "expiry_month must be dropped in V12");
        assertTrue(transactionColumns.contains("card_last4"));
        assertTrue(transactionColumns.contains("card_brand"));
        assertTrue(transactionColumns.contains("gateway"));
        assertTrue(transactionColumns.contains("gateway_txn_ref"));
    }
}
