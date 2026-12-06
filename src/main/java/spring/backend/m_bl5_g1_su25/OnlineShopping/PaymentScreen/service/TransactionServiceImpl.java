package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.TransactionDTO;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.TransactionStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository.PaymentRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository.TransactionRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransactionServiceImpl implements TransactionService {

    private final TransactionRepository transactionRepository;
    private final OrderRepository orderRepos;
    private final PaymentRepository paymentRepos;
    private final OrderService orderService;

    @Override
    @Transactional
    public Transaction create(TransactionDTO transaction) {
        Order order = orderRepos.findByIdForUpdate(transaction.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin đơn hàng"));
        return saveMaskedTransaction(transaction, order, resolvePayableOrderPayment(transaction, order));
    }

    @Override
    @Transactional
    public Transaction createForUser(TransactionDTO transaction, CustomUserDetails actor) {
        if (actor == null) {
            throw new AccessDeniedException("Bạn cần đăng nhập để thanh toán");
        }
        Order order = orderRepos.findByIdForUpdate(transaction.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin đơn hàng"));
        boolean isStaffOrAdmin = actor.getRole() == Role.STAFF || actor.getRole() == Role.ADMIN;
        boolean isOwner = (order.getCustomer() != null && order.getCustomer().getCustomer_id().equals(actor.getUserId()))
                || (order.getPaymentMethod() != null && order.getPaymentMethod().getUser() != null
                    && order.getPaymentMethod().getUser().getUser_id().equals(actor.getUserId()));
        if (!isStaffOrAdmin && !isOwner) {
            throw new AccessDeniedException("Bạn không có quyền thanh toán đơn hàng này");
        }
        return saveMaskedTransaction(transaction, order, resolvePayableOrderPayment(transaction, order));
    }

    /**
     * An order can be paid once, only while PENDING, and only with its own Payment record.
     * The client-supplied paymentMethodId is never trusted on its own.
     */
    private Payment resolvePayableOrderPayment(TransactionDTO dto, Order order) {
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new BusinessException("Chỉ có thể thanh toán đơn hàng đang chờ xử lý");
        }
        if (transactionRepository.existsByOrderIdAndStatus(order.getOrder_id(), TransactionStatus.SUCCESS)) {
            throw new BusinessException("Đơn hàng này đã được thanh toán");
        }
        Payment payment = order.getPaymentMethod();
        if (payment == null) {
            throw new ResourceNotFoundException("Không tìm thấy thông tin thanh toán");
        }
        if (dto.getPaymentMethodId() != null && !dto.getPaymentMethodId().equals(payment.getPayment_id())) {
            throw new AccessDeniedException("Thông tin thanh toán không thuộc đơn hàng này");
        }
        return payment;
    }

    private Transaction saveMaskedTransaction(TransactionDTO dto, Order order, Payment payment) {
        String digits = dto.getCardNumber() != null ? dto.getCardNumber().replaceAll("[^0-9]", "") : "";
        String last4;
        String brand;
        if (digits.length() >= 4) {
            last4 = digits.substring(digits.length() - 4);
            brand = detectCardBrand(digits);
        } else if (dto.getCardLast4() != null && dto.getCardLast4().matches("\\d{4}")) {
            last4 = dto.getCardLast4();
            brand = dto.getCardBrand() != null && !dto.getCardBrand().isBlank() ? dto.getCardBrand() : "CARD";
        } else {
            throw new BusinessException("Số thẻ không hợp lệ");
        }

        Transaction transEntity = Transaction.builder()
                .order(order)
                .paymentMethod(payment)
                .amount(order.getGrandTotal())
                .status(TransactionStatus.SUCCESS)
                .verificationCode(UUID.randomUUID().toString())
                .cardFullName(dto.getCardFullName())
                .cardLast4(last4)
                .cardBrand(brand)
                .expiryMonth(dto.getExpiryMonth())
                .build();
        Transaction saved = transactionRepository.save(transEntity);
        orderService.markPaid(order.getOrder_id());
        return saved;
    }

    private String detectCardBrand(String digits) {
        if (digits.startsWith("4")) {
            return "VISA";
        }
        if (digits.matches("^5[1-5].*") || digits.matches("^2(2[2-9][1-9]|2[3-9]\\d|[3-6]\\d\\d|7[01]\\d|720).*")) {
            return "MASTERCARD";
        }
        if (digits.startsWith("35")) {
            return "JCB";
        }
        if (digits.startsWith("34") || digits.startsWith("37")) {
            return "AMEX";
        }
        return "OTHER";
    }

    @Override
    public Optional<Transaction> getById(Integer id) {
        return transactionRepository.findById(id);
    }

    @Override
    public Page<Transaction> getByFilter(LocalDateTime startDate,
                                         LocalDateTime endDate,
                                         int pageNo,
                                         int pageSize,
                                         String orderBy,
                                         boolean isDesc) {
        Sort sort = isDesc ? Sort.by(orderBy).descending() : Sort.by(orderBy).ascending();
        Pageable pageable = PageRequest.of(pageNo, pageSize, sort);
        return transactionRepository.findByFilters(null, startDate, endDate, pageable);
    }

    @Override
    public Optional<Transaction> findLatestSuccessByOrderId(Integer orderId) {
        return transactionRepository
                .findLatestByOrderIdAndStatus(orderId, TransactionStatus.SUCCESS, PageRequest.of(0, 1))
                .stream()
                .findFirst();
    }

    @Override
    public Optional<Transaction> findLatestByUserId(Integer userId) {
        return transactionRepository
                .findLatestByUserId(userId, PageRequest.of(0, 1))
                .stream()
                .findFirst();
    }

    @Override
    public Optional<Transaction> findLatestByUserIdAndCardLast4(Integer userId, String cardLast4) {
        return transactionRepository
                .findLatestByUserIdAndCardLast4(userId, cardLast4, PageRequest.of(0, 1))
                .stream()
                .findFirst();
    }

    @Override
    public List<String> findCardLast4sByUserId(Integer userId) {
        return transactionRepository.findCardLast4s(userId);
    }
}
