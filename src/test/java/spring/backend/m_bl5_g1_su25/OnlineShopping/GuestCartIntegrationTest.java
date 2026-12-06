package spring.backend.m_bl5_g1_su25.OnlineShopping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.web.servlet.MvcResult;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.GuestCartService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

/** Phase 2 completion: a visitor's cart lives in the (Redis-backed) session and is merged on sign-in. */
class GuestCartIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CartItemService cartItemService;

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessionRepository;

    /** Browser stand-in: sessions live in Redis (Spring Session), so they travel in the SESSION cookie. */
    private final class Browser {
        private Cookie session;

        MvcResult send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
                throws Exception {
            if (session != null) {
                request.cookie(session);
            }
            MvcResult result = mockMvc.perform(request).andReturn();
            Cookie issued = result.getResponse().getCookie("SESSION");
            if (issued != null && !issued.getValue().isEmpty()) {
                session = issued;
            }
            return result;
        }

        String sessionId() {
            return new String(Base64.getDecoder().decode(session.getValue()), StandardCharsets.UTF_8);
        }
    }

    @Test
    void visitorCanAddUpdateRemoveAndSeeCartWithoutSigningIn() throws Exception {
        Product product = createProduct("Guest Cart Lamp", new BigDecimal("200000.00"), 5);
        String id = product.getProduct_id().toString();
        Browser browser = new Browser();

        assertThat(browser.send(post("/cart/add").with(csrf()).param("productId", id).param("quantity", "2"))
                        .getResponse().getRedirectedUrl())
                .isEqualTo("/cart/cart-list?result=success");
        assertThat(count(browser)).isEqualTo("2");
        MvcResult page = browser.send(get("/cart/cart-list"));
        assertThat(page.getResponse().getStatus()).isEqualTo(200);
        assertThat(page.getResponse().getContentAsString(StandardCharsets.UTF_8)).contains("Guest Cart Lamp");

        // More than stock is refused and the cart is unchanged.
        assertThat(browser.send(post("/cart/update").with(csrf()).param("cartItemId", id).param("quantity", "6"))
                        .getResponse().getRedirectedUrl())
                .isEqualTo("/cart/cart-list?result=fail");
        assertThat(count(browser)).isEqualTo("2");

        browser.send(post("/cart/update").with(csrf()).param("cartItemId", id).param("quantity", "4"));
        assertThat(count(browser)).isEqualTo("4");

        browser.send(post("/cart/delete").with(csrf()).param("cartItemId", id));
        assertThat(count(browser)).isEqualTo("0");
    }

    @Test
    void visitorStillNeedsToSignInToCheckout() throws Exception {
        mockMvc.perform(get("/checkout"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern(
                        "**/authority/signin"));
    }

    @Test
    void guestCartIsMergedIntoSavedCartOnSignInCappedAtStock() throws Exception {
        User customer = createCustomerUser("guest_merge", "Secret@123");
        Product alreadySaved = createProduct("Merge Saved Mug", new BigDecimal("50000.00"), 3);
        Product onlyInGuest = createProduct("Merge Guest Pen", new BigDecimal("10000.00"), 10);
        cartItemService.addToCart(customer.getUser_id(), alreadySaved.getProduct_id(), 2);

        Browser browser = new Browser();
        browser.send(post("/cart/add").with(csrf())
                .param("productId", alreadySaved.getProduct_id().toString())
                .param("quantity", "3"));
        browser.send(post("/cart/add").with(csrf())
                .param("productId", onlyInGuest.getProduct_id().toString())
                .param("quantity", "4"));

        MvcResult login = browser.send(post("/authority/signin").with(csrf())
                .with(request -> {
                    request.setRemoteAddr("10.60.0.1");
                    return request;
                })
                .param("username", customer.getUsername())
                .param("password", "Secret@123"));
        assertThat(login.getResponse().getRedirectedUrl()).doesNotContain("error");

        List<CartItem> saved = cartItemService.getCartByUser(customer.getUser_id());
        assertThat(saved)
                .extracting(item -> item.getProduct().getProduct_id(), CartItem::getQuantity)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(alreadySaved.getProduct_id(), 3), // 2 + 3, capped at stock 3
                        org.assertj.core.groups.Tuple.tuple(onlyInGuest.getProduct_id(), 4));
        Session session = sessionRepository.findById(browser.sessionId());
        assertThat(session).isNotNull();
        assertThat(session.<Object>getAttribute(GuestCartService.SESSION_KEY)).isNull();
        assertThat(count(browser)).isEqualTo("7");
    }

    private String count(Browser browser) throws Exception {
        return browser.send(get("/cart/count")).getResponse().getContentAsString();
    }
}
