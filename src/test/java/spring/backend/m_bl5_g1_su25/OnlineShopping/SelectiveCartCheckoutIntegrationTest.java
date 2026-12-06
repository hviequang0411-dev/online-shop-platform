package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderDetailRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SelectiveCartCheckoutIntegrationTest extends AbstractIntegrationTest {

    @Autowired private CartItemService cartItemService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderDetailRepository orderDetailRepository;

    @Test
    void checkingOutSelectedItemsKeepsUnselectedItemsInCartAndPreventsIdor() throws Exception {
        ensureLocationData();
        User alice = createCustomerUser("sel_alice", "Secret@123");
        User bob = createCustomerUser("sel_bob", "Secret@123");

        Product keepProd = createProduct("Keep Item", new BigDecimal("200000.00"), 10);
        Product buyProd = createProduct("Buy Item", new BigDecimal("600000.00"), 10);

        cartItemService.addToCart(alice.getUser_id(), keepProd.getProduct_id(), 1);
        cartItemService.addToCart(alice.getUser_id(), buyProd.getProduct_id(), 1);
        cartItemService.addToCart(bob.getUser_id(), keepProd.getProduct_id(), 1);

        List<CartItem> aliceCart = cartItemService.getCartByUser(alice.getUser_id());
        Integer keepItemId = aliceCart.stream()
                .filter(c -> c.getProduct().getProduct_id().equals(keepProd.getProduct_id()))
                .findFirst().orElseThrow().getCart_item_id();
        Integer buyItemId = aliceCart.stream()
                .filter(c -> c.getProduct().getProduct_id().equals(buyProd.getProduct_id()))
                .findFirst().orElseThrow().getCart_item_id();
        Integer bobItemId = cartItemService.getCartByUser(bob.getUser_id()).get(0).getCart_item_id();

        // Bob's cartItemId rejected with 403 Forbidden for Alice
        mockMvc.perform(get("/checkout")
                        .param("cartItemIds", String.valueOf(bobItemId))
                        .with(user(CustomUserDetails.from(alice))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/checkout/create")
                        .with(user(CustomUserDetails.from(alice)))
                        .with(csrf())
                        .param("name", "Alice")
                        .param("email", alice.getEmail())
                        .param("phone", "0901112233")
                        .param("province", "01")
                        .param("ward", "00001")
                        .param("address", "15 Hang Dao")
                        .param("cartItemIds", String.valueOf(bobItemId))
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().isForbidden());

        // Checkout page scoped to buyItemId shows only buyProd price (600,000)
        MvcResult checkoutView = mockMvc.perform(get("/checkout")
                        .param("cartItemIds", String.valueOf(buyItemId))
                        .with(user(CustomUserDetails.from(alice))))
                .andExpect(status().isOk())
                .andReturn();
        BigDecimal shownSubtotal = (BigDecimal) checkoutView.getModelAndView().getModel().get("originalPrice");
        assertEquals(0, new BigDecimal("600000.00").compareTo(shownSubtotal));

        // Submit checkout with only buyItemId
        mockMvc.perform(post("/checkout/create")
                        .with(user(CustomUserDetails.from(alice)))
                        .with(csrf())
                        .param("name", "Alice")
                        .param("email", alice.getEmail())
                        .param("phone", "0901112233")
                        .param("province", "01")
                        .param("ward", "00001")
                        .param("address", "15 Hang Dao")
                        .param("cartItemIds", String.valueOf(buyItemId))
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().is3xxRedirection());

        Order created = orderRepository.findAll().stream()
                .filter(o -> o.getCustomer() != null && o.getCustomer().getCustomer_id().equals(alice.getUser_id()))
                .findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("600000.00").compareTo(created.getSubtotal()));
        assertEquals(1, orderDetailRepository.findOrderDetailByOrder_id(created.getOrder_id()).size());

        // Unselected item remains in Alice's cart and its stock is untouched
        List<CartItem> remaining = cartItemService.getCartByUser(alice.getUser_id());
        assertEquals(1, remaining.size());
        assertEquals(keepItemId, remaining.get(0).getCart_item_id());
        assertEquals(10, productRepository.findById(keepProd.getProduct_id()).orElseThrow().getQuantity());
        assertEquals(9, productRepository.findById(buyProd.getProduct_id()).orElseThrow().getQuantity());
    }
}
