package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.shipping.provider", havingValue = "zone", matchIfMissing = true)
public class ZoneShippingFeeCalculator implements ShippingFeeCalculator {

    private enum Region {
        NORTH, CENTRAL, SOUTH
    }

    private final ShippingProperties properties;

    @Override
    public BigDecimal calculateFee(String destinationProvinceCode, int totalWeightGrams, BigDecimal subtotal) {
        if (subtotal == null || subtotal.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal threshold = properties.getFreeShippingThreshold();
        if (threshold != null && threshold.signum() > 0 && subtotal.compareTo(threshold) >= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        String warehouseCode = normalizeCode(properties.getWarehouseProvinceCode());
        String destCode = normalizeCode(destinationProvinceCode);
        if (destCode.isEmpty()) {
            destCode = warehouseCode;
        }

        BigDecimal baseFee;
        if (destCode.equals(warehouseCode)) {
            baseFee = nonNegative(properties.getIntraProvinceFee());
        } else if (regionOf(destCode) == regionOf(warehouseCode)) {
            baseFee = nonNegative(properties.getSameRegionFee());
        } else {
            baseFee = nonNegative(properties.getCrossRegionFee());
        }

        int baseWeight = Math.max(properties.getBaseWeightGrams(), 1);
        BigDecimal extraFee = BigDecimal.ZERO;
        if (totalWeightGrams > baseWeight) {
            int extraKg = (totalWeightGrams - baseWeight + 999) / 1000;
            extraFee = nonNegative(properties.getExtraPerKgFee()).multiply(BigDecimal.valueOf(extraKg));
        }

        return baseFee.add(extraFee).setScale(2, RoundingMode.HALF_UP);
    }

    private static Region regionOf(String provinceCode) {
        try {
            int numeric = Integer.parseInt(provinceCode);
            if (numeric >= 1 && numeric <= 37) {
                return Region.NORTH;
            }
            if (numeric >= 38 && numeric <= 68) {
                return Region.CENTRAL;
            }
            if (numeric >= 70 && numeric <= 96) {
                return Region.SOUTH;
            }
        } catch (NumberFormatException ignored) {
            // Fall back to central zone for non-GSO custom codes.
        }
        return Region.CENTRAL;
    }

    private static String normalizeCode(String code) {
        return code == null ? "" : code.trim();
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        return (value == null || value.signum() < 0) ? BigDecimal.ZERO : value;
    }
}
