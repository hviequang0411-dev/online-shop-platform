package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping;

import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;

import java.math.BigDecimal;
import java.util.List;

public interface ShippingFeeCalculator {

    BigDecimal calculateFee(String destinationProvinceCode, int totalWeightGrams, BigDecimal subtotal);

    default int calculateTotalWeightGrams(List<CartItem> items) {
        if (items == null || items.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (CartItem item : items) {
            if (item == null || item.getProduct() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                continue;
            }
            total += item.getProduct().getWeightGramsOrDefault() * item.getQuantity();
        }
        return total;
    }
}
