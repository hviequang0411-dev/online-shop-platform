package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service;

import org.springframework.data.domain.Page;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.TransactionDTO;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.VnPayIpnResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

public interface TransactionService {
    Transaction create(TransactionDTO transaction);

    Transaction createForUser(TransactionDTO transaction, CustomUserDetails actor);

    VnPayIpnResponse processVnPayIpn(Map<String, String> params);

    Optional<Transaction> getById(Integer id);

    Page<Transaction> getByFilter(LocalDateTime startDate,
            LocalDateTime endDate,
            int pageNo,
            int pageSize,
            String orderBy,
            boolean isDesc);

    Optional<Transaction> findLatestSuccessByOrderId(Integer orderId);
}
