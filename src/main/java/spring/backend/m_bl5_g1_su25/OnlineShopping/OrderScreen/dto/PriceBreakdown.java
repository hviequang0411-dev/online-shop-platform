package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto;

import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;

@Value
@Builder
public class PriceBreakdown {
    BigDecimal subtotal;
    BigDecimal discount;
    BigDecimal shippingFee;
    BigDecimal tax;
    BigDecimal grandTotal;
}
