package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Voucher;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.VoucherType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.job.ExpiredUnpaidOrderCleanupJob;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.VoucherRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway.VnPayGateway;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway.VnPayProperties;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository.TransactionRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VnPayAndAutoCancelIntegrationTest extends AbstractIntegrationTest {

    @Autowired private CartItemService cartItemService;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private VoucherRepository voucherRepository;
    @Autowired private VnPayGateway vnPayGateway;
    @Autowired private ExpiredUnpaidOrderCleanupJob cleanupJob;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void vnPayGatewayHidesWhenUnconfiguredAndSignsValidRedirectUrl() throws Exception {
        VnPayGateway disabledGateway = new VnPayGateway(new VnPayProperties());
        assertFalse(disabledGateway.isEnabled());
        assertThrows(BusinessException.class, () -> disabledGateway.createPaymentUrl(new Order(), "127.0.0.1"));

        ensureLocationData();
        User customer = createCustomerUser("vnp_url", "Secret@123");
        Product product = createProduct("VNPay URL Item", new BigDecimal("500000.00"), 5);
        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);

        Integer orderId = createOrder(customer, PaymentType.VNPAY, null);
        MvcResult redirectResult = mockMvc.perform(post("/payment/vnpay/create")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("orderId", String.valueOf(orderId)))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String redirectUrl = redirectResult.getResponse().getRedirectedUrl();
        assertNotNull(redirectUrl);
        assertTrue(redirectUrl.startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?"));
        assertTrue(redirectUrl.contains("vnp_SecureHash="));
    }

    @Test
    void ipnRejectsBadSignatureAndBadAmountAndIsIdempotentOnRepeatSuccess() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("vnp_ipn", "Secret@123");
        Product product = createProduct("VNPay IPN Item", new BigDecimal("500000.00"), 5);
        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);
        Integer orderId = createOrder(customer, PaymentType.VNPAY, null);
        Order order = orderRepository.findById(orderId).orElseThrow();
        long expectedVnpAmount = order.getGrandTotal().multiply(BigDecimal.valueOf(100)).longValue();

        // 1. Return page is display-only and does NOT mark order paid
        Map<String, String> okParams = signedIpnParams(orderId, expectedVnpAmount, "14001", "00");
        mockMvc.perform(get("/payment/vnpay/return")
                        .param("vnp_TmnCode", okParams.get("vnp_TmnCode"))
                        .param("vnp_Amount", okParams.get("vnp_Amount"))
                        .param("vnp_TxnRef", okParams.get("vnp_TxnRef"))
                        .param("vnp_TransactionNo", okParams.get("vnp_TransactionNo"))
                        .param("vnp_ResponseCode", "00")
                        .param("vnp_TransactionStatus", "00")
                        .param("vnp_SecureHash", okParams.get("vnp_SecureHash")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("thành công")));
        assertEquals(PaymentStatus.UNPAID, orderRepository.findById(orderId).orElseThrow().getPaymentStatus());

        // 2. Wrong signature rejected (97)
        mockMvc.perform(get("/api/payment/vnpay/ipn")
                        .param("vnp_TmnCode", okParams.get("vnp_TmnCode"))
                        .param("vnp_Amount", okParams.get("vnp_Amount"))
                        .param("vnp_TxnRef", okParams.get("vnp_TxnRef"))
                        .param("vnp_TransactionNo", okParams.get("vnp_TransactionNo"))
                        .param("vnp_ResponseCode", "00")
                        .param("vnp_TransactionStatus", "00")
                        .param("vnp_SecureHash", "0000deadbeef"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("97"));
        assertEquals(PaymentStatus.UNPAID, orderRepository.findById(orderId).orElseThrow().getPaymentStatus());

        // 3. Wrong amount rejected (04)
        Map<String, String> badAmountParams = signedIpnParams(orderId, expectedVnpAmount + 10000, "14002", "00");
        mockMvc.perform(get("/api/payment/vnpay/ipn")
                        .param("vnp_TmnCode", badAmountParams.get("vnp_TmnCode"))
                        .param("vnp_Amount", badAmountParams.get("vnp_Amount"))
                        .param("vnp_TxnRef", badAmountParams.get("vnp_TxnRef"))
                        .param("vnp_TransactionNo", badAmountParams.get("vnp_TransactionNo"))
                        .param("vnp_ResponseCode", "00")
                        .param("vnp_TransactionStatus", "00")
                        .param("vnp_SecureHash", badAmountParams.get("vnp_SecureHash")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("04"));
        assertEquals(PaymentStatus.UNPAID, orderRepository.findById(orderId).orElseThrow().getPaymentStatus());

        // 4. First valid IPN -> RspCode 00, marks PAID, writes 1 Transaction
        mockMvc.perform(get("/api/payment/vnpay/ipn")
                        .param("vnp_TmnCode", okParams.get("vnp_TmnCode"))
                        .param("vnp_Amount", okParams.get("vnp_Amount"))
                        .param("vnp_TxnRef", okParams.get("vnp_TxnRef"))
                        .param("vnp_TransactionNo", okParams.get("vnp_TransactionNo"))
                        .param("vnp_ResponseCode", "00")
                        .param("vnp_TransactionStatus", "00")
                        .param("vnp_SecureHash", okParams.get("vnp_SecureHash")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"));

        Order afterFirst = orderRepository.findById(orderId).orElseThrow();
        assertEquals(PaymentStatus.PAID, afterFirst.getPaymentStatus());
        assertNotNull(afterFirst.getPaidAt());

        // 5. Repeat identical IPN -> RspCode 02 idempotent, still only 1 Transaction row
        mockMvc.perform(get("/api/payment/vnpay/ipn")
                        .param("vnp_TmnCode", okParams.get("vnp_TmnCode"))
                        .param("vnp_Amount", okParams.get("vnp_Amount"))
                        .param("vnp_TxnRef", okParams.get("vnp_TxnRef"))
                        .param("vnp_TransactionNo", okParams.get("vnp_TransactionNo"))
                        .param("vnp_ResponseCode", "00")
                        .param("vnp_TransactionStatus", "00")
                        .param("vnp_SecureHash", okParams.get("vnp_SecureHash")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("02"));

        List<Transaction> orderTxns = transactionRepository.findAll().stream()
                .filter(t -> t.getOrder() != null && t.getOrder().getOrder_id().equals(orderId))
                .toList();
        assertEquals(1, orderTxns.size());
    }

    @Test
    void expiredUnpaidVnpayOrderIsAutoCancelledAndRestoresStockAndVoucherWhilePaidOrderRemains() {
        ensureLocationData();
        User customer = createCustomerUser("vnp_expire", "Secret@123");
        Product product = createProduct("Expire Watch", new BigDecimal("600000.00"), 10);
        Voucher voucher = voucherRepository.save(Voucher.builder()
                .code("EXPIRE10")
                .type(VoucherType.FIXED)
                .value(new BigDecimal("50000.00"))
                .minOrderAmount(new BigDecimal("100000.00"))
                .usageLimit(5)
                .perUserLimit(2)
                .startsAt(LocalDateTime.now().minusDays(1))
                .expiresAt(LocalDateTime.now().plusDays(10))
                .active(true)
                .build());

        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 2);
        Integer expiredUnpaidId = createOrder(customer, PaymentType.VNPAY, voucher.getCode());

        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);
        Integer expiredPaidId = createOrder(customer, PaymentType.VNPAY, null);
        orderService.markPaid(expiredPaidId);

        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);
        Integer expiredCodId = createOrder(customer, PaymentType.CASH_ON_DELIVERY, null);

        // Age all three orders 45 minutes into the past
        LocalDateTime fortyFiveMinutesAgo = LocalDateTime.now().minusMinutes(45);
        jdbcTemplate.update("UPDATE `order` SET created_at = ? WHERE order_id IN (?, ?, ?)",
                fortyFiveMinutesAgo, expiredUnpaidId, expiredPaidId, expiredCodId);

        cleanupJob.cancelExpiredUnpaidOrders();
        Integer shedlockRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM shedlock WHERE name = 'cancelExpiredUnpaidOrders'", Integer.class);
        assertEquals(1, shedlockRows);

        // Expired unpaid VNPay order cancelled, stock +2 restored (10 - 2 - 1 - 1 + 2 = 8), voucher released (0)
        assertEquals(OrderStatus.CANCELLED, orderRepository.findById(expiredUnpaidId).orElseThrow().getStatus());
        assertEquals(8, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());
        assertEquals(0, voucherRepository.findById(voucher.getVoucherId()).orElseThrow().getUsedCount());

        // Paid VNPay order and COD order remain PENDING
        assertEquals(OrderStatus.PENDING, orderRepository.findById(expiredPaidId).orElseThrow().getStatus());
        assertEquals(OrderStatus.PENDING, orderRepository.findById(expiredCodId).orElseThrow().getStatus());
    }

    private Integer createOrder(User user, PaymentType paymentType, String voucherCode) {
        OrderRequest req = new OrderRequest();
        req.setUserId(user.getUser_id());
        req.setName(user.getUsername());
        req.setEmail(user.getEmail());
        req.setPhone("0901234567");
        req.setProvince("01");
        req.setWard("00001");
        req.setAddress("12 Trang Tien");
        req.setVoucherCode(voucherCode);
        req.setPaymentType(paymentType);
        return orderService.checkout(req);
    }

    private Map<String, String> signedIpnParams(Integer orderId, long amountVnp, String txnNo, String responseCode) {
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_TmnCode", "TESTTMN01");
        params.put("vnp_Amount", String.valueOf(amountVnp));
        params.put("vnp_TxnRef", orderId + "-" + txnNo);
        params.put("vnp_TransactionNo", txnNo);
        params.put("vnp_ResponseCode", responseCode);
        params.put("vnp_TransactionStatus", responseCode);
        params.put("vnp_SecureHash", vnPayGateway.signParams(params));
        return params;
    }
}
