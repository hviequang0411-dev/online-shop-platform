package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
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

class CheckoutIdempotencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired private CartItemService cartItemService;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;

    @Test
    void concurrentCheckoutWithSameIdempotencyKeyCreatesOnlyOneOrder() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("idem_race", "Secret@123");
        Product product = createProduct("Idem Race Item", new BigDecimal("200000.00"), 10);
        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 2);

        String key = UUID.randomUUID().toString();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> task = () -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                OrderRequest req = new OrderRequest();
                req.setUserId(customer.getUser_id());
                req.setName("Idem User");
                req.setEmail(customer.getEmail());
                req.setPhone("0901122334");
                req.setProvince("01");
                req.setWard("00001");
                req.setAddress("100 Hang Trong");
                req.setIdempotencyKey(key);
                req.setPaymentType(PaymentType.CASH_ON_DELIVERY);
                return orderService.checkout(req);
            };
            Future<Integer> f1 = pool.submit(task);
            Future<Integer> f2 = pool.submit(task);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            go.countDown();

            Integer id1 = f1.get();
            Integer id2 = f2.get();
            assertEquals(id1, id2);
        } finally {
            pool.shutdownNow();
        }

        List<Order> customerOrders = orderRepository.findAll().stream()
                .filter(o -> o.getCustomer() != null && o.getCustomer().getCustomer_id().equals(customer.getUser_id()))
                .toList();
        assertEquals(1, customerOrders.size());
        assertEquals(8, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());
    }

    @Test
    void duplicateHttpPostWithSameIdempotencyKeyRedirectsToSameOrder() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("idem_http", "Secret@123");
        Product product = createProduct("Idem Http Item", new BigDecimal("150000.00"), 5);
        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);

        MvcResult checkoutPage = mockMvc.perform(get("/checkout").with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        String key = (String) checkoutPage.getModelAndView().getModel().get("idempotencyKey");
        assertNotNull(key);
        assertFalse(key.isBlank());

        MvcResult first = mockMvc.perform(post("/checkout/create")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("name", "Http Idem")
                        .param("email", customer.getEmail())
                        .param("phone", "0909887766")
                        .param("province", "01")
                        .param("ward", "00001")
                        .param("address", "25 Ly Thuong Kiet")
                        .param("idempotencyKey", key)
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        MvcResult second = mockMvc.perform(post("/checkout/create")
                        .with(user(CustomUserDetails.from(customer)))
                        .with(csrf())
                        .param("name", "Http Idem")
                        .param("email", customer.getEmail())
                        .param("phone", "0909887766")
                        .param("province", "01")
                        .param("ward", "00001")
                        .param("address", "25 Ly Thuong Kiet")
                        .param("idempotencyKey", key)
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        assertEquals(first.getResponse().getRedirectedUrl(), second.getResponse().getRedirectedUrl());
        assertEquals(4, productRepository.findById(product.getProduct_id()).orElseThrow().getQuantity());
    }
}
