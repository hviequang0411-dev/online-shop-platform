package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service;


import org.springframework.data.domain.Page;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.TransactionDTO;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TransactionService {
    Transaction create(TransactionDTO transaction);

    Transaction createForUser(TransactionDTO transaction, CustomUserDetails actor);

    Optional<Transaction> getById(Integer id);

    Page<Transaction> getByFilter(LocalDateTime startDate,
                                  LocalDateTime endDate,
                                  int pageNo,
                                  int pageSize,
                                  String orderBy,
                                  boolean isDesc);

    Optional<Transaction> findLatestSuccessByOrderId(Integer orderId);

    Optional<Transaction> findLatestByUserId(Integer userId);

    Optional<Transaction> findLatestByUserIdAndCardLast4(Integer userId, String cardLast4);

    List<String> findCardLast4sByUserId(Integer userId);
}

