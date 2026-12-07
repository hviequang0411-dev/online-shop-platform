package spring.backend.m_bl5_g1_su25.OnlineShopping;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.CheckoutQuoteResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Voucher;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.VoucherType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.VoucherRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.PricingService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping.ShippingFeeCalculator;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ShippingAndVoucherPricingIntegrationTest extends AbstractIntegrationTest {

    @Autowired private CartItemService cartItemService;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private VoucherRepository voucherRepository;
    @Autowired private PricingService pricingService;
    @Autowired private ShippingFeeCalculator shippingFeeCalculator;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void voucherAndZoneShippingMatchAcrossCartQuoteCheckoutOrderAndSummary() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("vouch_pricing", "Secret@123");
        Product item = createProduct("Heavy Tea Set", new BigDecimal("250000.00"), 10);
        item.setWeightGrams(1500); // > 1000g -> +5,000 weight surcharge (15,000 + 5,000 = 20,000 in province 01)
        productRepository.save(item);
        cartItemService.addToCart(customer.getUser_id(), item.getProduct_id(), 1);

        Voucher voucher = voucherRepository.save(Voucher.builder()
                .code("SAVE30K")
                .type(VoucherType.FIXED)
                .value(new BigDecimal("30000.00"))
                .minOrderAmount(new BigDecimal("100000.00"))
                .usageLimit(10)
                .perUserLimit(1)
                .startsAt(LocalDateTime.now().minusHours(1))
                .expiresAt(LocalDateTime.now().plusDays(10))
                .active(true)
                .build());

        // Apply voucher via real Redis SESSION cookie (login first or capture SESSION cookie)
        MvcResult voucherPost = mockMvc.perform(post("/cart/voucher")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("voucherCode", voucher.getCode()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Cookie sessionCookie = voucherPost.getResponse().getCookie("SESSION");
        assertNotNull(sessionCookie, "Spring Session Redis should set SESSION cookie");

        // Expected: subtotal 250,000, shipping 20,000, discount 30,000, taxable 220,000, tax 17,600, total 257,600
        BigDecimal expectedShipping = shippingFeeCalculator.calculateFee("01", 1500, new BigDecimal("250000.00"));
        assertEquals(0, new BigDecimal("20000.00").compareTo(expectedShipping));
        PriceBreakdown expected = pricingService.calculate(new BigDecimal("250000.00"), new BigDecimal("30000.00"), expectedShipping);

        // 1. /cart/cart-list
        MvcResult cartRes = mockMvc.perform(get("/cart/cart-list")
                        .cookie(sessionCookie)
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        assertModelMatches(expected, cartRes.getModelAndView().getModel());

        // 2. /api/checkout/quote
        String quoteJson = mockMvc.perform(get("/api/checkout/quote")
                        .with(user(CustomUserDetails.from(customer)))
                        .param("voucherCode", "SAVE30K")
                        .param("provinceCode", "01"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        CheckoutQuoteResponse quote = objectMapper.readValue(quoteJson, CheckoutQuoteResponse.class);
        assertTrue(quote.isValid());
        assertEquals(0, expected.getSubtotal().compareTo(quote.getSubtotal()));
        assertEquals(0, expected.getDiscount().compareTo(quote.getDiscount()));
        assertEquals(0, expected.getShippingFee().compareTo(quote.getShippingFee()));
        assertEquals(0, expected.getTax().compareTo(quote.getTax()));
        assertEquals(0, expected.getGrandTotal().compareTo(quote.getGrandTotal()));

        // 3. /checkout page
        MvcResult checkoutRes = mockMvc.perform(get("/checkout")
                        .cookie(sessionCookie)
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        assertModelMatches(expected, checkoutRes.getModelAndView().getModel());

        // 4. Submit order via /checkout/create using session voucher
        MvcResult createRes = mockMvc.perform(post("/checkout/create")
                        .cookie(sessionCookie)
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("name", "Voucher Customer")
                        .param("email", customer.getEmail())
                        .param("phone", "0905556667")
                        .param("province", "01")
                        .param("ward", "00001")
                        .param("address", "88 Kim Ma")
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        List<Order> orders = orderRepository.findAll();
        Order persisted = orders.stream()
                .filter(o -> o.getCustomer() != null && o.getCustomer().getCustomer_id().equals(customer.getUser_id()))
                .findFirst().orElseThrow();
        assertEquals("SAVE30K", persisted.getVoucherCode());
        assertEquals(0, expected.getGrandTotal().compareTo(persisted.getGrandTotal()));
        assertTrue(createRes.getResponse().getRedirectedUrl().contains("/order/order-list/" + persisted.getOrder_id()));

        // Session voucher should be cleared after successful checkout
        MvcResult postCheckoutCheckoutPage = mockMvc.perform(get("/checkout")
                        .cookie(sessionCookie)
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        assertNull(postCheckoutCheckoutPage.getModelAndView().getModel().get("appliedVoucherCode"));

        // 5. Order summary page matches persisted breakdown
        MvcResult summaryRes = mockMvc.perform(get("/order/order-list/" + persisted.getOrder_id())
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        assertModelMatches(expected, summaryRes.getModelAndView().getModel());

        // 6. Cancelling order releases voucher usage count back to 0
        mockMvc.perform(post("/order/" + persisted.getOrder_id() + "/status")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("status", OrderStatus.CANCELLED.name())
                        .param("redirectTo", "detail"))
                .andExpect(status().is3xxRedirection());
        assertEquals(0, voucherRepository.findById(voucher.getVoucherId()).orElseThrow().getUsedCount());
    }

    @Test
    void concurrentCheckoutWithSingleLimitVoucherAllowsOnlyOneWinner() throws Exception {
        ensureLocationData();
        User alice = createCustomerUser("race_v_alice", "Secret@123");
        User bob = createCustomerUser("race_v_bob", "Secret@123");
        Product product = createProduct("Concurrent Voucher Item", new BigDecimal("200000.00"), 10);

        cartItemService.addToCart(alice.getUser_id(), product.getProduct_id(), 1);
        cartItemService.addToCart(bob.getUser_id(), product.getProduct_id(), 1);

        Voucher singleUse = voucherRepository.save(Voucher.builder()
                .code("ONLYONE")
                .type(VoucherType.PERCENT)
                .value(new BigDecimal("10.00"))
                .minOrderAmount(new BigDecimal("100000.00"))
                .usageLimit(1)
                .perUserLimit(1)
                .startsAt(LocalDateTime.now().minusHours(1))
                .expiresAt(LocalDateTime.now().plusDays(5))
                .active(true)
                .build());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> taskA = () -> attemptCheckout(alice, singleUse.getCode(), ready, go);
            Callable<Boolean> taskB = () -> attemptCheckout(bob, singleUse.getCode(), ready, go);
            Future<Boolean> fa = pool.submit(taskA);
            Future<Boolean> fb = pool.submit(taskB);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            go.countDown();

            int successes = (fa.get() ? 1 : 0) + (fb.get() ? 1 : 0);
            assertEquals(1, successes, "Exactly one concurrent checkout should claim the single-limit voucher");
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, voucherRepository.findById(singleUse.getVoucherId()).orElseThrow().getUsedCount());
        assertEquals(9, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());
    }

    private boolean attemptCheckout(User u, String voucherCode, CountDownLatch ready, CountDownLatch go) throws Exception {
        ready.countDown();
        go.await(5, TimeUnit.SECONDS);
        OrderRequest req = new OrderRequest();
        req.setUserId(u.getUser_id());
        req.setName(u.getUsername());
        req.setEmail(u.getEmail());
        req.setPhone("0901112223");
        req.setProvince("01");
        req.setWard("00001");
        req.setAddress("123 Pho Hue");
        req.setVoucherCode(voucherCode);
        req.setPaymentType(PaymentType.CASH_ON_DELIVERY);
        try {
            orderService.checkout(req);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private void assertModelMatches(PriceBreakdown expected, Map<String, Object> model) {
        assertEq(expected.getSubtotal(), (BigDecimal) model.get("originalPrice"));
        assertEq(expected.getDiscount(), (BigDecimal) model.get("savings"));
        assertEq(expected.getShippingFee(), (BigDecimal) model.get("storePickup"));
        assertEq(expected.getTax(), (BigDecimal) model.get("tax"));
        assertEq(expected.getGrandTotal(), (BigDecimal) model.get("total"));
    }

    private void assertEq(BigDecimal expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, expected.compareTo(actual), "Expected " + expected + " but got " + actual);
    }
}
