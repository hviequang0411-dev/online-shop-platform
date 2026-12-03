package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service;

import org.junit.jupiter.api.Test;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PricingServiceTest {

    private final PricingService pricingService = new PricingService();

    @Test
    void calculateLineTotal_usesExactBigDecimalWithHalfUpScale2() {
        BigDecimal lineTotal = pricingService.calculateLineTotal(new BigDecimal("199999.99"), 3);
        assertEquals(new BigDecimal("599999.97"), lineTotal);
    }

    @Test
    void calculate_computesEightPercentTaxAndGrandTotal() {
        PriceBreakdown breakdown = pricingService.calculate(new BigDecimal("654500.00"));

        assertEquals(new BigDecimal("654500.00"), breakdown.getSubtotal());
        assertEquals(new BigDecimal("0.00"), breakdown.getDiscount());
        assertEquals(new BigDecimal("0.00"), breakdown.getShippingFee());
        assertEquals(new BigDecimal("52360.00"), breakdown.getTax());
        assertEquals(new BigDecimal("706860.00"), breakdown.getGrandTotal());
    }

    @Test
    void calculate_capsDiscountAtSubtotalAndAddsShippingAfterTax() {
        PriceBreakdown breakdown = pricingService.calculate(
                new BigDecimal("100000.00"),
                new BigDecimal("150000.00"),
                new BigDecimal("30000.00")
        );

        assertEquals(new BigDecimal("100000.00"), breakdown.getSubtotal());
        assertEquals(new BigDecimal("100000.00"), breakdown.getDiscount());
        assertEquals(new BigDecimal("30000.00"), breakdown.getShippingFee());
        assertEquals(new BigDecimal("0.00"), breakdown.getTax());
        assertEquals(new BigDecimal("30000.00"), breakdown.getGrandTotal());
    }

    @Test
    void calculateFromCart_aggregatesCartItemsDeterministically() {
        Product p1 = new Product();
        p1.setPrice(new BigDecimal("125500.00"));
        Product p2 = new Product();
        p2.setPrice(new BigDecimal("49500.00"));

        CartItem c1 = CartItem.builder().product(p1).quantity(2).build();
        CartItem c2 = CartItem.builder().product(p2).quantity(1).build();

        PriceBreakdown breakdown = pricingService.calculateFromCart(List.of(c1, c2));

        assertEquals(new BigDecimal("300500.00"), breakdown.getSubtotal());
        assertEquals(new BigDecimal("24040.00"), breakdown.getTax());
        assertEquals(new BigDecimal("324540.00"), breakdown.getGrandTotal());
    }
}
