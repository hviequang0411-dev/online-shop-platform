package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service;

import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class PricingService {

    public static final BigDecimal TAX_RATE = new BigDecimal("0.08");

    public BigDecimal calculateLineTotal(BigDecimal unitPrice, int quantity) {
        if (unitPrice == null || quantity <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return unitPrice.setScale(2, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal sumSubtotal(List<CartItem> cartItems) {
        if (cartItems == null || cartItems.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return cartItems.stream()
                .map(item -> calculateLineTotal(item.getProduct().getEffectivePrice(),
                        item.getQuantity() != null ? item.getQuantity() : 0))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public PriceBreakdown calculateFromCart(List<CartItem> cartItems) {
        return calculate(sumSubtotal(cartItems), BigDecimal.ZERO, BigDecimal.ZERO);
    }

    public PriceBreakdown calculate(BigDecimal rawSubtotal) {
        return calculate(rawSubtotal, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    public PriceBreakdown calculate(BigDecimal rawSubtotal, BigDecimal rawDiscount, BigDecimal rawShippingFee) {
        BigDecimal subtotal = normalize(rawSubtotal);
        BigDecimal discount = normalize(rawDiscount).min(subtotal);
        BigDecimal shippingFee = normalize(rawShippingFee);

        BigDecimal taxableAmount = subtotal.subtract(discount).max(BigDecimal.ZERO);
        BigDecimal tax = taxableAmount.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal grandTotal = taxableAmount.add(shippingFee).add(tax).setScale(2, RoundingMode.HALF_UP);

        return PriceBreakdown.builder()
                .subtotal(subtotal)
                .discount(discount)
                .shippingFee(shippingFee)
                .tax(tax)
                .grandTotal(grandTotal)
                .build();
    }

    private BigDecimal normalize(BigDecimal value) {
        if (value == null || value.signum() < 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
