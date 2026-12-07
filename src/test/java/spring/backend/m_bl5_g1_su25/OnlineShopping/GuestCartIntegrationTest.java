package spring.backend.m_bl5_g1_su25.OnlineShopping;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GuestCartIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CartItemService cartItemService;

    @Test
    void guestCanManageSessionCartAndItMergesCappedByStockOnLogin() throws Exception {
        Product prodA = createProduct("Guest Prod A", new BigDecimal("120000.00"), 5);
        Product prodB = createProduct("Guest Prod B", new BigDecimal("80000.00"), 10);

        User customer = createCustomerUser("guest_merge_user", "Secret@123");
        cartItemService.addToCart(customer.getUser_id(), prodA.getProduct_id(), 2);

        // Anonymous user adds 4 units of prodA and 2 units of prodB to Redis session cart
        MvcResult addA = mockMvc.perform(post("/cart/add")
                        .with(csrf())
                        .param("productId", String.valueOf(prodA.getProduct_id()))
                        .param("quantity", "4"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cart/cart-list?result=success"))
                .andReturn();
        Cookie guestCookie = addA.getResponse().getCookie("SESSION");
        assertNotNull(guestCookie);

        mockMvc.perform(post("/cart/add")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("productId", String.valueOf(prodB.getProduct_id()))
                        .param("quantity", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cart/cart-list?result=success"));

        mockMvc.perform(get("/cart/count").cookie(guestCookie))
                .andExpect(status().isOk())
                .andExpect(content().string("6"));

        MvcResult guestView = mockMvc.perform(get("/cart/cart-list").cookie(guestCookie))
                .andExpect(status().isOk())
                .andReturn();
        BigDecimal guestSubtotal = (BigDecimal) guestView.getModelAndView().getModel().get("originalPrice");
        // 4 * 120,000 + 2 * 80,000 = 640,000
        assertEquals(0, new BigDecimal("640000.00").compareTo(guestSubtotal));

        // Update prodB qty to 3 while anonymous
        mockMvc.perform(post("/cart/update")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("cartItemId", String.valueOf(prodB.getProduct_id()))
                        .param("quantity", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cart/cart-list?result=success"));

        // Perform real form login using the same Redis SESSION cookie
        MvcResult loginResult = mockMvc.perform(post("/authority/signin")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("username", customer.getUsername())
                        .param("password", "Secret@123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Cookie authedCookie = loginResult.getResponse().getCookie("SESSION");
        if (authedCookie == null) {
            authedCookie = guestCookie;
        }

        // Merged DB cart: prodA = min(2 + 4, stock=5) = 5, prodB = 3
        List<CartItem> merged = cartItemService.getCartByUser(customer.getUser_id());
        assertEquals(2, merged.size());
        int qtyA = merged.stream().filter(c -> c.getProduct().getProduct_id().equals(prodA.getProduct_id()))
                .findFirst().orElseThrow().getQuantity();
        int qtyB = merged.stream().filter(c -> c.getProduct().getProduct_id().equals(prodB.getProduct_id()))
                .findFirst().orElseThrow().getQuantity();
        assertEquals(5, qtyA);
        assertEquals(3, qtyB);

        // Cart page after login reflects merged DB cart
        mockMvc.perform(get("/cart/count").cookie(authedCookie))
                .andExpect(status().isOk())
                .andExpect(content().string("8"));
    }

    @Test
    void guestCartRejectsQuantityAboveStockAndOutOfStockProducts() throws Exception {
        Product limited = createProduct("Guest Limited", new BigDecimal("50000.00"), 3);
        Product soldOut = createProduct("Guest Sold Out", new BigDecimal("50000.00"), 0);

        MvcResult first = mockMvc.perform(post("/cart/add")
                        .with(csrf())
                        .param("productId", String.valueOf(limited.getProduct_id()))
                        .param("quantity", "2"))
                .andExpect(redirectedUrl("/cart/cart-list?result=success"))
                .andReturn();
        Cookie guestCookie = first.getResponse().getCookie("SESSION");
        assertNotNull(guestCookie);

        // 2 already in the cart + 2 more > stock of 3
        mockMvc.perform(post("/cart/add")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("productId", String.valueOf(limited.getProduct_id()))
                        .param("quantity", "2"))
                .andExpect(redirectedUrl("/cart/cart-list?result=fail"));
        mockMvc.perform(post("/cart/update")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("cartItemId", String.valueOf(limited.getProduct_id()))
                        .param("quantity", "4"))
                .andExpect(redirectedUrl("/cart/cart-list?result=fail"));
        mockMvc.perform(post("/cart/add")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("productId", String.valueOf(soldOut.getProduct_id()))
                        .param("quantity", "1"))
                .andExpect(redirectedUrl("/cart/cart-list?result=fail"));

        mockMvc.perform(get("/cart/count").cookie(guestCookie))
                .andExpect(status().isOk())
                .andExpect(content().string("2"));
    }

    @Test
    void guestCanDeleteALineFromTheSessionCart() throws Exception {
        Product keep = createProduct("Guest Keep", new BigDecimal("40000.00"), 10);
        Product remove = createProduct("Guest Remove", new BigDecimal("60000.00"), 10);

        MvcResult first = mockMvc.perform(post("/cart/add")
                        .with(csrf())
                        .param("productId", String.valueOf(keep.getProduct_id()))
                        .param("quantity", "1"))
                .andReturn();
        Cookie guestCookie = first.getResponse().getCookie("SESSION");
        assertNotNull(guestCookie);
        mockMvc.perform(post("/cart/add")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("productId", String.valueOf(remove.getProduct_id()))
                        .param("quantity", "2"))
                .andExpect(redirectedUrl("/cart/cart-list?result=success"));

        mockMvc.perform(post("/cart/delete")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("cartItemId", String.valueOf(remove.getProduct_id())))
                .andExpect(redirectedUrl("/cart/cart-list?result=success"));

        mockMvc.perform(get("/cart/count").cookie(guestCookie))
                .andExpect(content().string("1"));
        MvcResult view = mockMvc.perform(get("/cart/cart-list").cookie(guestCookie))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, new BigDecimal("40000.00").compareTo(
                (BigDecimal) view.getModelAndView().getModel().get("originalPrice")));
    }

    @Test
    void guestWithACartMustSignInToCheckout() throws Exception {
        Product product = createProduct("Guest Checkout", new BigDecimal("70000.00"), 10);
        MvcResult first = mockMvc.perform(post("/cart/add")
                        .with(csrf())
                        .param("productId", String.valueOf(product.getProduct_id()))
                        .param("quantity", "1"))
                .andReturn();
        Cookie guestCookie = first.getResponse().getCookie("SESSION");
        assertNotNull(guestCookie);

        mockMvc.perform(get("/checkout").cookie(guestCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/authority/signin"));
        mockMvc.perform(post("/checkout/create")
                        .cookie(guestCookie)
                        .with(csrf())
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/authority/signin"));
    }
}
