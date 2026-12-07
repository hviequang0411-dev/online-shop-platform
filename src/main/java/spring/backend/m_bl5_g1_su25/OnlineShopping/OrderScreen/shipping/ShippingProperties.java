package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@ConfigurationProperties(prefix = "app.shipping")
@Getter
@Setter
public class ShippingProperties {
    private String provider = "zone";
    private String warehouseProvinceCode = "01";
    private BigDecimal freeShippingThreshold = new BigDecimal("500000.00");
    private BigDecimal intraProvinceFee = new BigDecimal("15000.00");
    private BigDecimal sameRegionFee = new BigDecimal("25000.00");
    private BigDecimal crossRegionFee = new BigDecimal("35000.00");
    private int baseWeightGrams = 1000;
    private BigDecimal extraPerKgFee = new BigDecimal("5000.00");
    private Ghn ghn = new Ghn();

    @Getter
    @Setter
    public static class Ghn {
        private String apiUrl = "";
        private String token = "";
        private String shopId = "";
    }
}
