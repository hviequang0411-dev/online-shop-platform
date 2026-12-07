package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Voucher;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.VoucherType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.VoucherRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class VoucherPerUserLimitConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired private CartItemService cartItemService;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private VoucherRepository voucherRepository;

    @Test
    void concurrentCheckoutsBySameCustomerUseAPerUserLimitedVoucherOnlyOnce() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("voucher_race", "Secret@123");
        Product first = createProduct("Race Kettle", new BigDecimal("200000.00"), 10);
        Product second = createProduct("Race Toaster", new BigDecimal("200000.00"), 10);
        cartItemService.addToCart(customer.getUser_id(), first.getProduct_id(), 1);
        cartItemService.addToCart(customer.getUser_id(), second.getProduct_id(), 1);
        List<CartItem> cart = cartItemService.getCartByUser(customer.getUser_id());
        assertEquals(2, cart.size());

        Voucher voucher = voucherRepository.save(Voucher.builder()
                .code("ONCEPERUSER")
                .type(VoucherType.FIXED)
                .value(new BigDecimal("20000.00"))
                .minOrderAmount(BigDecimal.ZERO)
                .usageLimit(100)
                .perUserLimit(1)
                .startsAt(LocalDateTime.now().minusHours(1))
                .expiresAt(LocalDateTime.now().plusDays(1))
                .active(true)
                .build());

        // Each checkout buys a different cart line (selective checkout) with its own idempotency key, so the only
        // thing that can stop the second one is the voucher's per-user limit.
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        Queue<Throwable> failures = new ConcurrentLinkedQueue<>();
        for (int i = 0; i < 2; i++) {
            Integer cartItemId = cart.get(i).getCart_item_id();
            String key = "voucher-race-" + i;
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(10, TimeUnit.SECONDS);
                    orderService.checkout(request(customer, cartItemId, key));
                    successes.incrementAndGet();
                } catch (Throwable ex) {
                    failures.add(ex);
                }
            });
        }
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));

        assertEquals(1, successes.get(), "Exactly one checkout may use the voucher; failures: " + failures);
        assertEquals(1, failures.size());
        assertTrue(failures.peek().getMessage().contains("hết lượt"),
                "The second checkout must fail on the per-user limit, got: " + failures.peek());
        assertEquals(1, voucherRepository.findById(voucher.getVoucherId()).orElseThrow().getUsedCount());
        long ordersWithVoucher = orderRepository.findAll().stream()
                .filter(o -> "ONCEPERUSER".equals(o.getVoucherCode()))
                .count();
        assertEquals(1, ordersWithVoucher);
    }

    private static OrderRequest request(User customer, Integer cartItemId, String idempotencyKey) {
        OrderRequest req = new OrderRequest();
        req.setUserId(customer.getUser_id());
        req.setName("Voucher Race");
        req.setEmail(customer.getEmail());
        req.setPhone("0905556667");
        req.setProvince("01");
        req.setWard("00001");
        req.setAddress("1 Race Street");
        req.setPaymentType(PaymentType.CASH_ON_DELIVERY);
        req.setVoucherCode("ONCEPERUSER");
        req.setIdempotencyKey(idempotencyKey);
        req.setCartItemIds(List.of(cartItemId));
        return req;
    }
}
