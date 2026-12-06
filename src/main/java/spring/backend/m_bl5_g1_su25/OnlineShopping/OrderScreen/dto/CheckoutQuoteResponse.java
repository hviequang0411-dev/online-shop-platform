package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutQuoteResponse {
    private boolean valid;
    private String message;
    private String voucherCode;
    private BigDecimal subtotal;
    private BigDecimal discount;
    private BigDecimal shippingFee;
    private BigDecimal tax;
    private BigDecimal grandTotal;
}
