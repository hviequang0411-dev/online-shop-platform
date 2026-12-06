package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway;

import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;

public interface PaymentGateway {

    PaymentType supports();

    boolean isEnabled();

    String createPaymentUrl(Order order, String clientIp);
}
