package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class VnPayGateway implements PaymentGateway {

    private static final DateTimeFormatter VNP_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final VnPayProperties properties;

    @Override
    public PaymentType supports() {
        return PaymentType.VNPAY;
    }

    @Override
    public boolean isEnabled() {
        return properties.isEnabled();
    }

    @Override
    public String createPaymentUrl(Order order, String clientIp) {
        if (!isEnabled()) {
            throw new BusinessException("Phương thức thanh toán VNPay chưa được cấu hình");
        }
        ZonedDateTime now = ZonedDateTime.now(VN_ZONE);
        ZonedDateTime expire = now.plusMinutes(Math.max(properties.getExpireMinutes(), 5));

        long vnpAmount = order.getGrandTotal()
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();

        String safeIp = (clientIp == null || clientIp.isBlank()) ? "127.0.0.1" : clientIp.trim();
        if ("0:0:0:0:0:0:0:1".equals(safeIp) || "::1".equals(safeIp)) {
            safeIp = "127.0.0.1";
        }

        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", properties.getVersion());
        params.put("vnp_Command", properties.getCommand());
        params.put("vnp_TmnCode", properties.getTmnCode());
        params.put("vnp_Amount", String.valueOf(vnpAmount));
        params.put("vnp_CurrCode", properties.getCurrCode());
        params.put("vnp_TxnRef", order.getOrder_id() + "-" + now.toInstant().toEpochMilli());
        params.put("vnp_OrderInfo", "Thanh toan don hang #" + order.getOrder_id());
        params.put("vnp_OrderType", properties.getOrderType());
        params.put("vnp_Locale", properties.getLocale());
        params.put("vnp_ReturnUrl", properties.getReturnUrl());
        params.put("vnp_IpAddr", safeIp);
        params.put("vnp_CreateDate", VNP_TIME.format(now));
        params.put("vnp_ExpireDate", VNP_TIME.format(expire));

        String query = buildCanonicalQuery(params);
        String secureHash = hmacSha512(properties.getHashSecret(), query);
        return properties.getPayUrl() + "?" + query + "&vnp_SecureHash=" + secureHash;
    }

    public String signParams(Map<String, String> params) {
        if (!isEnabled()) {
            throw new BusinessException("VNPay secret chưa được cấu hình");
        }
        return hmacSha512(properties.getHashSecret(), buildCanonicalQuery(params));
    }

    public boolean verifySignature(Map<String, String> params) {
        if (!isEnabled() || params == null || params.isEmpty()) {
            return false;
        }
        String receivedHash = params.get("vnp_SecureHash");
        if (receivedHash == null || receivedHash.isBlank()) {
            return false;
        }
        String expectedHash = hmacSha512(properties.getHashSecret(), buildCanonicalQuery(params));
        return MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                receivedHash.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }

    public static Integer extractOrderId(String txnRef) {
        if (txnRef == null || txnRef.isBlank()) {
            return null;
        }
        String clean = txnRef.trim();
        int dashIdx = clean.indexOf('-');
        String prefix = dashIdx > 0 ? clean.substring(0, dashIdx) : clean;
        try {
            return Integer.parseInt(prefix);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String buildCanonicalQuery(Map<String, String> params) {
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();
            if (key == null || val == null || val.isBlank()) {
                continue;
            }
            if ("vnp_SecureHash".equals(key) || "vnp_SecureHashType".equals(key)) {
                continue;
            }
            sorted.put(key, val);
        }

        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            if (!first) {
                sb.append('&');
            }
            first = false;
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.US_ASCII));
            sb.append('=');
            sb.append(URLEncoder.encode(entry.getValue(), StandardCharsets.US_ASCII));
        }
        return sb.toString();
    }

    private static String hmacSha512(String key, String data) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA512");
            SecretKeySpec secretKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
            hmac.init(secretKey);
            byte[] bytes = hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(String.format("%02x", b & 0xff));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể tạo chữ ký HMAC-SHA512", ex);
        }
    }
}
