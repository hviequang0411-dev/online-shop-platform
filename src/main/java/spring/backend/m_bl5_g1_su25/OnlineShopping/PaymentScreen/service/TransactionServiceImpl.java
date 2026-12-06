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
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.TransactionDTO;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.VnPayIpnResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.TransactionStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway.VnPayGateway;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository.TransactionRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.metrics.ShopMetrics;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransactionServiceImpl implements TransactionService {

    private final TransactionRepository transactionRepository;
    private final OrderRepository orderRepos;
    private final OrderService orderService;
    private final VnPayGateway vnPayGateway;
    private final ShopMetrics shopMetrics;

    @Override
    @Transactional
    public Transaction create(TransactionDTO transaction) {
        if (transaction == null || transaction.getOrderId() == null) {
            throw new ResourceNotFoundException("Không tìm thấy thông tin đơn hàng");
        }
        Order order = orderRepos.findByIdForUpdate(transaction.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin đơn hàng"));
        return saveGatewayTransaction(transaction, order, resolvePayableOrderPayment(transaction, order));
    }

    @Override
    @Transactional
    public Transaction createForUser(TransactionDTO transaction, CustomUserDetails actor) {
        if (actor == null) {
            throw new AccessDeniedException("Bạn cần đăng nhập để thanh toán");
        }
        if (transaction == null || transaction.getOrderId() == null) {
            throw new ResourceNotFoundException("Không tìm thấy thông tin đơn hàng");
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
        return saveGatewayTransaction(transaction, order, resolvePayableOrderPayment(transaction, order));
    }

    @Override
    @Transactional
    public VnPayIpnResponse processVnPayIpn(Map<String, String> params) {
        if (!vnPayGateway.verifySignature(params)) {
            shopMetrics.paymentFailed(new BusinessException("invalid_signature"));
            return VnPayIpnResponse.of("97", "Invalid Checksum");
        }

        Integer orderId = VnPayGateway.extractOrderId(params.get("vnp_TxnRef"));
        if (orderId == null) {
            shopMetrics.paymentFailed(new ResourceNotFoundException("order_not_found"));
            return VnPayIpnResponse.of("01", "Order not found");
        }
        Order order = orderRepos.findByIdForUpdate(orderId).orElse(null);
        if (order == null) {
            shopMetrics.paymentFailed(new ResourceNotFoundException("order_not_found"));
            return VnPayIpnResponse.of("01", "Order not found");
        }

        long expectedAmount = order.getGrandTotal()
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
        long receivedAmount;
        try {
            receivedAmount = Long.parseLong(params.getOrDefault("vnp_Amount", "-1"));
        } catch (NumberFormatException ex) {
            shopMetrics.paymentFailed(new BusinessException("invalid_amount"));
            return VnPayIpnResponse.of("04", "Invalid Amount");
        }
        if (receivedAmount != expectedAmount) {
            shopMetrics.paymentFailed(new BusinessException("invalid_amount"));
            return VnPayIpnResponse.of("04", "Invalid Amount");
        }

        String rawTxnRef = params.getOrDefault("vnp_TxnRef", String.valueOf(orderId));
        String vnpTxnNo = params.getOrDefault("vnp_TransactionNo", "0");
        String gatewayTxnRef = "VNPAY:" + rawTxnRef + ":" + vnpTxnNo;
        if (gatewayTxnRef.length() > 100) {
            gatewayTxnRef = gatewayTxnRef.substring(0, 100);
        }

        if (transactionRepository.findByGatewayTxnRef(gatewayTxnRef).isPresent()
                || order.getPaymentStatus() == PaymentStatus.PAID
                || transactionRepository.existsByOrderIdAndStatus(orderId, TransactionStatus.SUCCESS)) {
            return VnPayIpnResponse.of("02", "Order already confirmed");
        }

        if (order.getStatus() != OrderStatus.PENDING) {
            return VnPayIpnResponse.of("02", "Order invalid state");
        }

        String responseCode = params.getOrDefault("vnp_ResponseCode", "99");
        String txnStatus = params.getOrDefault("vnp_TransactionStatus", responseCode);
        boolean success = "00".equals(responseCode) && "00".equals(txnStatus);

        Transaction transEntity = Transaction.builder()
                .order(order)
                .paymentMethod(order.getPaymentMethod())
                .amount(order.getGrandTotal())
                .status(success ? TransactionStatus.SUCCESS : TransactionStatus.FAILED)
                .verificationCode(UUID.randomUUID().toString())
                .gateway("VNPAY")
                .gatewayTxnRef(gatewayTxnRef)
                .responseCode(responseCode)
                .build();
        transactionRepository.save(transEntity);

        if (success) {
            orderService.markPaid(orderId);
        } else {
            shopMetrics.paymentFailed(new BusinessException("gateway_declined"));
        }
        return VnPayIpnResponse.of("00", "Confirm Success");
    }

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

    private Transaction saveGatewayTransaction(TransactionDTO dto, Order order, Payment payment) {
        String txnRef = (dto.getGatewayTxnRef() != null && !dto.getGatewayTxnRef().isBlank())
                ? dto.getGatewayTxnRef().trim()
                : "TXN-" + order.getOrder_id() + "-" + UUID.randomUUID();
        if (txnRef.length() > 100) {
            txnRef = txnRef.substring(0, 100);
        }
        String gateway = (dto.getGateway() != null && !dto.getGateway().isBlank())
                ? dto.getGateway().trim()
                : (payment.getPaymentType() != null ? payment.getPaymentType().name() : "VNPAY");

        Transaction transEntity = Transaction.builder()
                .order(order)
                .paymentMethod(payment)
                .amount(order.getGrandTotal())
                .status(TransactionStatus.SUCCESS)
                .verificationCode(UUID.randomUUID().toString())
                .gateway(gateway)
                .gatewayTxnRef(txnRef)
                .responseCode(dto.getResponseCode() != null ? dto.getResponseCode() : "00")
                .build();
        Transaction saved = transactionRepository.save(transEntity);
        orderService.markPaid(order.getOrder_id());
        return saved;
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
}
