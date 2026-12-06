package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ZoneShippingFeeCalculatorTest {

    private ZoneShippingFeeCalculator calculator;

    @BeforeEach
    void setUp() {
        ShippingProperties properties = new ShippingProperties();
        calculator = new ZoneShippingFeeCalculator(properties);
    }

    @Test
    void emptyCartOrAboveFreeThresholdReturnsZeroShipping() {
        assertEquals(new BigDecimal("0.00"), calculator.calculateFee("01", 500, BigDecimal.ZERO));
        assertEquals(new BigDecimal("0.00"), calculator.calculateFee("79", 2500, new BigDecimal("500000.00")));
        assertEquals(new BigDecimal("0.00"), calculator.calculateFee("48", 500, new BigDecimal("654500.00")));
    }

    @Test
    void appliesZoneRatesBelowFreeShippingThreshold() {
        BigDecimal belowThreshold = new BigDecimal("200000.00");
        assertEquals(new BigDecimal("15000.00"), calculator.calculateFee("01", 500, belowThreshold));
        assertEquals(new BigDecimal("15000.00"), calculator.calculateFee(null, 1000, belowThreshold));
        assertEquals(new BigDecimal("25000.00"), calculator.calculateFee("31", 1000, belowThreshold));
        assertEquals(new BigDecimal("35000.00"), calculator.calculateFee("48", 1000, belowThreshold));
        assertEquals(new BigDecimal("35000.00"), calculator.calculateFee("79", 1000, belowThreshold));
    }

    @Test
    void addsExtraWeightFeePerStartedKilogramAboveBaseWeight() {
        BigDecimal belowThreshold = new BigDecimal("200000.00");
        // 2,200g -> 1,200g above 1,000g -> rounds up to 2 extra kg -> +10,000
        assertEquals(new BigDecimal("25000.00"), calculator.calculateFee("01", 2200, belowThreshold));
        assertEquals(new BigDecimal("45000.00"), calculator.calculateFee("79", 2200, belowThreshold));
    }
}
