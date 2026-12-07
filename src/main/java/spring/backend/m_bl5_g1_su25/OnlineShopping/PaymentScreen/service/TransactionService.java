package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service;

import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.VnPayIpnResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;

import java.util.Map;
import java.util.Optional;

public interface TransactionService {

    VnPayIpnResponse processVnPayIpn(Map<String, String> params);

    Optional<Transaction> findLatestSuccessByOrderId(Integer orderId);
}
