package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class Phase2ReviewFixesIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CartItemService cartItemService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Test
    void discountedProductIsChargedTheSalePriceShownOnItsPage() {
        ensureLocationData();
        User customer = createCustomerUser("sale_cust", "Secret@123");
        Product product = createProduct("Sale Item", new BigDecimal("200000.00"), 10);
        product.setDiscount(10);
        product.setSalePrice(new BigDecimal("180000.00"));
        productRepository.save(product);

        cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 2);
        assertEquals(0, new BigDecimal("360000.00").compareTo(cartItemService.getCartTotalPrice(customer.getUser_id())));

        OrderRequest request = new OrderRequest();
        request.setUserId(customer.getUser_id());
        request.setName("Sale Customer");
        request.setPhone("0903334445");
        request.setProvince("01");
        request.setWard("00001");
        request.setAddress("1 Trang Tien");
        request.setPaymentType(PaymentType.CASH_ON_DELIVERY);
        Order order = orderRepository.findById(orderService.checkout(request)).orElseThrow();

        assertEquals(0, new BigDecimal("360000.00").compareTo(order.getSubtotal()));
    }

    @Test
    void unknownSortParametersFallBackInsteadOfFailing() throws Exception {
        mockMvc.perform(get("/guest").param("sort", "doesNotExist,desc").param("size", "100000"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("currentSort", "createdAt,desc"))
                .andExpect(model().attribute("pageSize", 50));
        mockMvc.perform(get("/guest").param("sort", "price"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("currentSort", "createdAt,desc"));

        User customer = createCustomerUser("sort_cust", "Secret@123");
        mockMvc.perform(get("/order/order-list")
                        .param("orderBy", "customer.user.password")
                        .param("status", "NOT_A_STATUS")
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andExpect(model().attribute("orderBy", "createdAt"));
        mockMvc.perform(get("/cart/cart-list")
                        .param("orderBy", "user.password")
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andExpect(model().attribute("orderBy", "createdAt"));
    }

    @Test
    void cartRejectsNonPositiveOrOverStockQuantities() {
        User customer = createCustomerUser("qty_cust", "Secret@123");
        Product product = createProduct("Qty Item", new BigDecimal("50000.00"), 3);

        assertThrows(BusinessException.class,
                () -> cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 0));
        CartItem item = cartItemService.addToCart(customer.getUser_id(), product.getProduct_id(), 1);

        assertThrows(BusinessException.class,
                () -> cartItemService.updateCartItem(customer.getUser_id(), item.getCart_item_id(), -2));
        assertThrows(BusinessException.class,
                () -> cartItemService.updateCartItem(customer.getUser_id(), item.getCart_item_id(), 4));
        assertEquals(3, cartItemService.updateCartItem(customer.getUser_id(), item.getCart_item_id(), 3).getQuantity());
    }
}
