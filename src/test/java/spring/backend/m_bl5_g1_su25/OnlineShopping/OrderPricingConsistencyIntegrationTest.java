package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.PricingService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderPricingConsistencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CartItemService cartItemService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PricingService pricingService;

    @Test
    void orderTotalsMatchAcrossCartCheckoutPaymentAndSummaryPages() throws Exception {
        ensureLocationData();
        User customer = createCustomerUser("pricing_cust", "Secret@123");

        Product itemA = createProduct("Pricing Item A", new BigDecimal("199000.00"), 10);
        Product itemB = createProduct("Pricing Item B", new BigDecimal("85500.00"), 10);

        cartItemService.addToCart(customer.getUser_id(), itemA.getProduct_id(), 2); // 398,000.00
        cartItemService.addToCart(customer.getUser_id(), itemB.getProduct_id(), 3); // 256,500.00
        // Subtotal = 654,500.00; 8% VAT = 52,360.00; GrandTotal = 706,860.00
        PriceBreakdown expected = pricingService.calculate(new BigDecimal("654500.00"));

        // 1. Cart page model attributes match expected breakdown
        MvcResult cartResult = mockMvc.perform(get("/cart/cart-list")
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        assertBreakdownMatchesModel(expected, cartResult.getModelAndView().getModel());

        // 2. Checkout page model attributes match expected breakdown
        MvcResult checkoutResult = mockMvc.perform(get("/checkout")
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        assertBreakdownMatchesModel(expected, checkoutResult.getModelAndView().getModel());

        // Place order via checkout
        OrderRequest request = new OrderRequest();
        request.setUserId(customer.getUser_id());
        request.setName("Pricing Customer");
        request.setEmail(customer.getEmail());
        request.setPhone("0903334445");
        request.setProvince("01");
        request.setWard("00001");
        request.setAddress("789 Hai Ba Trung");
        request.setPaymentType(PaymentType.CREDIT_CARD);

        Integer orderId = orderService.checkout(request);
        Order persisted = orderRepository.findById(orderId).orElseThrow();
        assertEquals(0, expected.getSubtotal().compareTo(persisted.getSubtotal()));
        assertEquals(0, expected.getDiscount().compareTo(persisted.getDiscount()));
        assertEquals(0, expected.getShippingFee().compareTo(persisted.getShippingFee()));
        assertEquals(0, expected.getTax().compareTo(persisted.getTax()));
        assertEquals(0, expected.getGrandTotal().compareTo(persisted.getGrandTotal()));

        // 3. Payment page model attributes match persisted snapshot
        MvcResult paymentResult = mockMvc.perform(get("/payment")
                        .param("orderId", String.valueOf(orderId))
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        assertBreakdownMatchesModel(expected, paymentResult.getModelAndView().getModel());

        // 4. Order summary page model attributes match persisted snapshot
        MvcResult summaryResult = mockMvc.perform(get("/order/order-list/" + orderId)
                        .with(user(CustomUserDetails.from(customer))))
                .andExpect(status().isOk())
                .andReturn();
        assertBreakdownMatchesModel(expected, summaryResult.getModelAndView().getModel());
    }

    private void assertBreakdownMatchesModel(PriceBreakdown expected, Map<String, Object> model) {
        assertBigDecimalEqual(expected.getSubtotal(), (BigDecimal) model.get("originalPrice"));
        assertBigDecimalEqual(expected.getDiscount(), (BigDecimal) model.get("savings"));
        assertBigDecimalEqual(expected.getShippingFee(), (BigDecimal) model.get("storePickup"));
        assertBigDecimalEqual(expected.getTax(), (BigDecimal) model.get("tax"));
        assertBigDecimalEqual(expected.getGrandTotal(), (BigDecimal) model.get("total"));
    }

    private void assertBigDecimalEqual(BigDecimal expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, expected.compareTo(actual),
                "Expected " + expected + " but got " + actual);
    }
}
