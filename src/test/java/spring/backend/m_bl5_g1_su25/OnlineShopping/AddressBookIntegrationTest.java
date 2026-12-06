package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.UserAddressService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AddressBookIntegrationTest extends AbstractIntegrationTest {

    @Autowired private UserAddressService userAddressService;
    @Autowired private CartItemService cartItemService;
    @Autowired private OrderRepository orderRepository;

    @Test
    void anonymousUserIsRedirectedFromAddressBook() throws Exception {
        mockMvc.perform(get("/profile/addresses"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/authority/signin"));
    }

    @Test
    void customerCrudAddressBookEnforcesOwnershipAndDefaultSwitching() throws Exception {
        ensureLocationData();
        User alice = createCustomerUser("addr_alice", "Secret@123");
        User bob = createCustomerUser("addr_bob", "Secret@123");

        // First address becomes default automatically
        mockMvc.perform(post("/profile/addresses")
                        .with(user(CustomUserDetails.from(alice)))
                        .with(csrf())
                        .param("label", "Nhà riêng")
                        .param("recipientName", "Alice Nguyen")
                        .param("phoneNumber", "0901112233")
                        .param("wardCode", "00001")
                        .param("streetAddress", "12 Hàng Bài")
                        .param("defaultAddress", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile/addresses"));

        // Second address set as default
        mockMvc.perform(post("/profile/addresses")
                        .with(user(CustomUserDetails.from(alice)))
                        .with(csrf())
                        .param("label", "Văn phòng")
                        .param("recipientName", "Alice Work")
                        .param("phoneNumber", "0904445566")
                        .param("wardCode", "00001")
                        .param("streetAddress", "99 Láng Hạ")
                        .param("defaultAddress", "true"))
                .andExpect(status().is3xxRedirection());

        List<UserAddress> list = userAddressService.getAddressesForUser(alice.getUser_id());
        assertEquals(2, list.size());
        UserAddress office = list.get(0);
        UserAddress home = list.get(1);
        assertEquals("Văn phòng", office.getLabel());
        assertTrue(office.isDefault());
        assertFalse(home.isDefault());

        // IDOR checks: Bob cannot edit, set-default, or delete Alice's address
        mockMvc.perform(post("/profile/addresses/" + office.getUser_address_id() + "/edit")
                        .with(user(CustomUserDetails.from(bob)))
                        .with(csrf())
                        .param("recipientName", "Hacker")
                        .param("phoneNumber", "0909999999")
                        .param("wardCode", "00001")
                        .param("streetAddress", "Hacked St"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/profile/addresses/" + home.getUser_address_id() + "/default")
                        .with(user(CustomUserDetails.from(bob)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/profile/addresses/" + office.getUser_address_id() + "/delete")
                        .with(user(CustomUserDetails.from(bob)))
                        .with(csrf()))
                .andExpect(status().isForbidden());
        assertEquals(2, userAddressService.getAddressesForUser(alice.getUser_id()).size());

        // Deleting default promotes remaining address to default
        mockMvc.perform(post("/profile/addresses/" + office.getUser_address_id() + "/delete")
                        .with(user(CustomUserDetails.from(alice)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());
        List<UserAddress> remaining = userAddressService.getAddressesForUser(alice.getUser_id());
        assertEquals(1, remaining.size());
        assertTrue(remaining.get(0).isDefault());
    }

    @Test
    void checkoutWithSavedAddressCreatesOrderWithoutHardcodedDistrictAndBlocksIdor() throws Exception {
        ensureLocationData();
        User alice = createCustomerUser("addr_co_alice", "Secret@123");
        User bob = createCustomerUser("addr_co_bob", "Secret@123");
        Product product = createProduct("Address Checkout Item", new BigDecimal("200000.00"), 10);

        mockMvc.perform(post("/profile/addresses")
                        .with(user(CustomUserDetails.from(alice)))
                        .with(csrf())
                        .param("label", "Nhà")
                        .param("recipientName", "Alice Saved")
                        .param("phoneNumber", "0907778899")
                        .param("wardCode", "00001")
                        .param("streetAddress", "10 Kim Mã"))
                .andExpect(status().is3xxRedirection());

        Integer aliceAddressId = userAddressService.getAddressesForUser(alice.getUser_id()).get(0).getUser_address_id();

        // Bob tries to checkout with Alice's addressId -> 403
        cartItemService.addToCart(bob.getUser_id(), product.getProduct_id(), 1);
        mockMvc.perform(post("/checkout/create")
                        .with(user(CustomUserDetails.from(bob)))
                        .with(csrf())
                        .param("addressId", String.valueOf(aliceAddressId))
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().isForbidden());

        // Alice checks out using her saved address
        cartItemService.addToCart(alice.getUser_id(), product.getProduct_id(), 1);
        mockMvc.perform(post("/checkout/create")
                        .with(user(CustomUserDetails.from(alice)))
                        .with(csrf())
                        .param("addressId", String.valueOf(aliceAddressId))
                        .param("paymentType", "CASH_ON_DELIVERY"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/order/order-list/*?result=success"));

        Order created = orderRepository.findOrdersByFilters(alice.getUser_id(), null, null, null, PageRequest.of(0, 5))
                .getContent().get(0);
        assertEquals("Alice Saved", created.getShippingInformation().getRecipientName());
        assertEquals("10 Kim Mã", created.getShippingInformation().getStreetAddress());
        assertNull(created.getShippingInformation().getDistrictName());
    }
}
