package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.vnpay")
@Getter
@Setter
public class VnPayProperties {
    private String tmnCode = "";
    private String hashSecret = "";
    private String payUrl = "";
    private String returnUrl = "";
    private String version = "2.1.0";
    private String command = "pay";
    private String currCode = "VND";
    private String locale = "vn";
    private String orderType = "other";
    private int expireMinutes = 30;

    public boolean isEnabled() {
        return notBlank(tmnCode) && notBlank(hashSecret) && notBlank(payUrl) && notBlank(returnUrl);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
