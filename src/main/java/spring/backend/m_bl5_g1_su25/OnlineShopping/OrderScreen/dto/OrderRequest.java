package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderRequest {
    private Integer userId;

    private Integer addressId;
    private boolean saveAddress;
    private String addressLabel;

    private String name;          // tên người nhận
    private String email;
    private String phone;
    private String country;
    private String province;      // province_code
    private String ward;          // ward_code
    private String address;       // số nhà, tên đường
    private String voucherCode;
    private String idempotencyKey;
    private List<Integer> cartItemIds;

    private PaymentType paymentType = PaymentType.CASH_ON_DELIVERY;
}
