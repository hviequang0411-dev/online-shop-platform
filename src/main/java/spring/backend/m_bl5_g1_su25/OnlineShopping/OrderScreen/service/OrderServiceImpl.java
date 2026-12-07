package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.service.AuditLogService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.repository.CartItemRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderStatusHistory;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.ShippingInformation;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.EmptyCartException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.InvalidOrderStateException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.OutOfStockException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.*;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping.ShippingFeeCalculator;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway.VnPayGateway;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository.PaymentRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.dto.request.UserAddressRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.UserAddressService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Province;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Ward;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.CustomerRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.OrderPlacedEvent;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.OrderStatusChangedEvent;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.PaymentSucceededEvent;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {
    private static final Map<OrderStatus, Set<OrderStatus>> CUSTOMER_TRANSITIONS = Map.of(
            OrderStatus.PENDING, Set.of(OrderStatus.CANCELLED),
            OrderStatus.DELIVERED, Set.of(OrderStatus.COMPLETED, OrderStatus.RETURN_REQUESTED)
    );
    private static final Set<OrderStatus> CUSTOMER_ELIGIBLE_TARGETS = Set.of(
            OrderStatus.CANCELLED, OrderStatus.COMPLETED, OrderStatus.RETURN_REQUESTED
    );

    private final CartItemService cartItemService;
    private final CacheEvictor cacheEvictor;
    private final PricingService pricingService;
    private final ShippingFeeCalculator shippingFeeCalculator;
    private final VoucherService voucherService;
    private final VnPayGateway vnPayGateway;
    private final UserAddressService userAddressService;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditLogService auditLogService;

    private final OrderRepository orderRepository;
    private final OrderDetailRepository orderDetailRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final ProvinceRepository provinceRepository;
    private final WardRepository wardRepository;
    private final ProductRepository productRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderStatusHistoryRepository statusHistoryRepository;

    @Override
    public Page<Order> filterOrders(Integer userId,
                                    OrderStatus status,
                                    LocalDateTime startDate,
                                    LocalDateTime endDate,
                                    Pageable pageable) {
        return orderRepository.findOrdersByFilters(userId, status, startDate, endDate, pageable);
    }

    @Override
    @Transactional
    public Order changeOrderStatus(Integer orderId, OrderStatus newStatus, CustomUserDetails actor) {
        return changeOrderStatus(orderId, newStatus, actor, null);
    }

    @Override
    @Transactional
    public Order changeOrderStatus(Integer orderId, OrderStatus newStatus, CustomUserDetails actor, String note) {
        if (actor == null) {
            throw new AccessDeniedException("Bạn cần đăng nhập để thực hiện thao tác này");
        }
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));

        if (!isStaffOrAdmin(actor)) {
            if (!isOrderOwner(order, actor.getUserId())) {
                throw new AccessDeniedException("Bạn không có quyền thay đổi trạng thái đơn hàng này");
            }
            if (newStatus == null || !CUSTOMER_ELIGIBLE_TARGETS.contains(newStatus)) {
                throw new AccessDeniedException("Bạn không có quyền chuyển đơn hàng sang trạng thái này");
            }
            Set<OrderStatus> allowedCustomerMoves = CUSTOMER_TRANSITIONS.getOrDefault(order.getStatus(), Set.of());
            if (!allowedCustomerMoves.contains(newStatus)) {
                if (newStatus == OrderStatus.CANCELLED) {
                    throw new InvalidOrderStateException("Chỉ có thể hủy đơn hàng khi đang chờ xác nhận");
                }
                throw new InvalidOrderStateException(
                        "Không thể chuyển đơn hàng từ \"" + order.getStatus().getLabel()
                                + "\" sang \"" + newStatus.getLabel() + "\"");
            }
        }
        OrderStatus previousStatus = order.getStatus();
        Order saved = transition(order, newStatus, actor.getUserId(), actor.getUsername(), note);
        if (isStaffOrAdmin(actor)) {
            auditLogService.recordWithActor(
                    actor.getUserId(),
                    actor.getUsername(),
                    "ORDER_STATUS_UPDATE",
                    "ORDER",
                    saved.getOrder_id(),
                    Map.of(
                            "fromStatus", previousStatus.name(),
                            "toStatus", newStatus.name(),
                            "note", note != null ? note : ""));
        }
        cacheEvictor.adminDashboardChanged();
        return saved;
    }

    @Override
    @Transactional
    public Order changeOrderStatusBySystem(Integer orderId, OrderStatus newStatus, String note) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
        return transition(order, newStatus, null, "Hệ thống", note);
    }

    @Override
    @Transactional
    public boolean cancelUnpaidExpiredOrder(Integer orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null
                || order.getStatus() != OrderStatus.PENDING
                || order.getPaymentStatus() != PaymentStatus.UNPAID
                || order.getPaymentMethod() == null
                || order.getPaymentMethod().getPaymentType() == PaymentType.CASH_ON_DELIVERY) {
            return false;
        }
        transition(order, OrderStatus.CANCELLED, null, "Hệ thống",
                "Tự động hủy đơn thanh toán trực tuyến quá hạn 30 phút");
        return true;
    }

    @Override
    @Transactional
    public void markPaid(Integer orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
        if (order.getPaymentStatus() != PaymentStatus.UNPAID) {
            return;
        }
        order.setPaymentStatus(PaymentStatus.PAID);
        order.setPaidAt(LocalDateTime.now());
        orderRepository.save(order);
        String gateway = (order.getPaymentMethod() != null && order.getPaymentMethod().getPaymentType() != null)
                ? order.getPaymentMethod().getPaymentType().name()
                : "ONLINE";
        eventPublisher.publishEvent(new PaymentSucceededEvent(
                order.getOrder_id(),
                resolveRecipientEmail(order),
                resolveRecipientName(order),
                order.getGrandTotal(),
                gateway));
        cacheEvictor.adminDashboardChanged();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderStatusHistory> getStatusHistory(Integer orderId) {
        return statusHistoryRepository.findByOrderIdOrderByCreatedAtAscIdAsc(orderId);
    }

    private Order transition(Order order, OrderStatus newStatus, Integer actorId, String actorName, String note) {
        OrderStatus current = order.getStatus();
        if (!current.canMoveTo(newStatus)) {
            throw new InvalidOrderStateException(
                    "Không thể chuyển đơn hàng từ \"" + current.getLabel() + "\" sang \""
                            + (newStatus != null ? newStatus.getLabel() : "null") + "\"");
        }
        if (newStatus == OrderStatus.REFUNDED
                && order.getPaymentStatus() != PaymentStatus.REFUND_PENDING
                && order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new InvalidOrderStateException("Đơn hàng chưa thanh toán nên không thể hoàn tiền");
        }

        if (newStatus.restoresStock()) {
            List<OrderDetail> details = orderDetailRepository.findOrderDetailByOrder_id(order.getOrder_id());
            for (OrderDetail detail : details) {
                if (detail.getProduct() != null && detail.getQuantity() != null && detail.getQuantity() > 0) {
                    productRepository.restoreStock(detail.getProduct().getProduct_id(), detail.getQuantity());
                    cacheEvictor.productStockChanged(detail.getProduct().getProduct_id());
                }
            }
            voucherService.releaseForOrder(order.getOrder_id());
        }

        boolean markedPaidOnDelivery = false;
        if ((newStatus == OrderStatus.CANCELLED || newStatus == OrderStatus.RETURNED)
                && order.getPaymentStatus() == PaymentStatus.PAID) {
            order.setPaymentStatus(PaymentStatus.REFUND_PENDING);
        } else if (newStatus == OrderStatus.REFUNDED) {
            order.setPaymentStatus(PaymentStatus.REFUNDED);
        } else if (newStatus == OrderStatus.DELIVERED
                && order.getPaymentStatus() == PaymentStatus.UNPAID
                && order.getPaymentMethod() != null
                && order.getPaymentMethod().getPaymentType() == PaymentType.CASH_ON_DELIVERY) {
            order.setPaymentStatus(PaymentStatus.PAID);
            order.setPaidAt(LocalDateTime.now());
            markedPaidOnDelivery = true;
        }

        order.setStatus(newStatus);
        Order saved = orderRepository.save(order);
        recordHistory(saved.getOrder_id(), current, newStatus, actorId, actorName, note);

        String recipientEmail = resolveRecipientEmail(saved);
        String recipientName = resolveRecipientName(saved);
        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                saved.getOrder_id(),
                recipientEmail,
                recipientName,
                current.name(),
                newStatus.name(),
                newStatus.getLabel(),
                note));
        if (markedPaidOnDelivery) {
            eventPublisher.publishEvent(new PaymentSucceededEvent(
                    saved.getOrder_id(),
                    recipientEmail,
                    recipientName,
                    saved.getGrandTotal(),
                    PaymentType.CASH_ON_DELIVERY.name()));
        }
        return saved;
    }

    private void recordHistory(Integer orderId, OrderStatus from, OrderStatus to,
                               Integer actorId, String actorName, String note) {
        String trimmedNote = (note != null && !note.isBlank()) ? note.trim() : null;
        if (trimmedNote != null && trimmedNote.length() > 255) {
            trimmedNote = trimmedNote.substring(0, 255);
        }
        statusHistoryRepository.save(OrderStatusHistory.builder()
                .orderId(orderId)
                .fromStatus(from)
                .toStatus(to)
                .changedBy(actorId)
                .changedByName(actorName)
                .note(trimmedNote)
                .build());
    }

    @Override
    @Transactional(readOnly = true)
    public Order getOrderForUser(Integer orderId, CustomUserDetails actor) {
        if (actor == null) {
            throw new AccessDeniedException("Bạn cần đăng nhập để xem đơn hàng");
        }
        Order order = orderRepository.findByIdWithDetails(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
        if (!isStaffOrAdmin(actor) && !isOrderOwner(order, actor.getUserId())) {
            throw new AccessDeniedException("Bạn không có quyền xem đơn hàng này");
        }
        return order;
    }

    private boolean isStaffOrAdmin(CustomUserDetails actor) {
        return actor.getRole() == Role.STAFF || actor.getRole() == Role.ADMIN;
    }

    private boolean isOrderOwner(Order order, Integer userId) {
        if (order.getCustomer() != null && order.getCustomer().getCustomer_id().equals(userId)) {
            return true;
        }
        return order.getPaymentMethod() != null
                && order.getPaymentMethod().getUser() != null
                && order.getPaymentMethod().getUser().getUser_id().equals(userId);
    }

    @Override
    public Order findById(Integer orderId) {
        return orderRepository.findById(orderId).orElse(null);
    }

    @Override
    public List<OrderDetail> findOrderDetailByOrderId(Integer orderId) {
        return orderDetailRepository.findOrderDetailByOrder_id(orderId);
    }

    @Override
    @Transactional
    public Integer checkout(OrderRequest request) {
        User user = userRepository.findByIdForUpdate(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng"));

        String idemKey = normalizeIdempotencyKey(request.getIdempotencyKey());
        if (idemKey != null) {
            Order existing = orderRepository.findByUserAndIdempotencyKey(user.getUser_id(), idemKey).orElse(null);
            if (existing != null) {
                return existing.getOrder_id();
            }
        }

        if (request.getPaymentType() == PaymentType.VNPAY && !vnPayGateway.isEnabled()) {
            throw new BusinessException("Phương thức thanh toán VNPay hiện tạm ngừng");
        }

        ShippingInformation shippingInformation = resolveShippingInformation(user.getUser_id(), request);

        List<CartItem> cartItems = cartItemService.getCartByUser(user.getUser_id());
        if (cartItems.isEmpty()) {
            throw new EmptyCartException("Giỏ hàng của bạn đang trống!");
        }

        List<Integer> requestedIds = request.getCartItemIds();
        boolean selectiveCheckout = requestedIds != null && !requestedIds.isEmpty();
        if (selectiveCheckout) {
            Set<Integer> ownedIds = cartItems.stream()
                    .map(CartItem::getCart_item_id)
                    .collect(Collectors.toSet());
            Set<Integer> requestedSet = new LinkedHashSet<>(requestedIds);
            if (!ownedIds.containsAll(requestedSet)) {
                throw new AccessDeniedException("Sản phẩm được chọn không thuộc giỏ hàng của bạn");
            }
            cartItems = cartItems.stream()
                    .filter(item -> requestedSet.contains(item.getCart_item_id()))
                    .toList();
        }

        // Snapshot item IDs & quantities sorted by product ID to prevent lock deadlocks
        List<CartItem> sortedItems = cartItems.stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getProduct_id()))
                .toList();

        record LineSnapshot(Integer productId, String productName, BigDecimal price, int quantity, int weightGrams) {}
        List<LineSnapshot> snapshots = sortedItems.stream()
                .map(item -> {
                    if (item.getQuantity() == null || item.getQuantity() <= 0) {
                        throw new BusinessException("Số lượng sản phẩm không hợp lệ");
                    }
                    Product product = item.getProduct();
                    return new LineSnapshot(product.getProduct_id(), product.getName(), product.getEffectivePrice(),
                            item.getQuantity(), product.getWeightGramsOrDefault());
                })
                .toList();

        // Atomically deduct stock for every item; throw OutOfStockException to trigger full rollback
        for (LineSnapshot line : snapshots) {
            int updated = productRepository.deductStock(line.productId(), line.quantity());
            if (updated == 0) {
                throw new OutOfStockException("Sản phẩm '" + line.productName() + "' không đủ tồn kho");
            }
            // Bulk UPDATE bypasses JPA callbacks; evicted only if the checkout commits.
            cacheEvictor.productStockChanged(line.productId());
        }

        User userRef = userRepository.getReferenceById(user.getUser_id());
        Customer customer = customerRepository.findById(user.getUser_id()).orElse(null);

        Payment payment = new Payment();
        payment.setPaymentType(request.getPaymentType());
        payment.setUser(userRef);
        paymentRepository.save(payment);

        Order order = new Order();
        order.setCustomer(customer);
        order.setShippingInformation(shippingInformation);
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.UNPAID);
        order.setPaymentMethod(payment);
        order.setIdempotencyKey(idemKey);
        order.setCreatedAt(LocalDateTime.now());
        order.setUpdatedAt(LocalDateTime.now());
        order.setShippingAddress(shippingInformation.getStreetAddress());

        BigDecimal subtotal = BigDecimal.ZERO;
        int totalWeightGrams = 0;
        Set<OrderDetail> orderDetails = new HashSet<>();
        for (LineSnapshot line : snapshots) {
            BigDecimal unitPrice = line.price().setScale(2, java.math.RoundingMode.HALF_UP);
            BigDecimal lineTotal = pricingService.calculateLineTotal(unitPrice, line.quantity());
            subtotal = subtotal.add(lineTotal);
            totalWeightGrams += line.weightGrams() * line.quantity();

            OrderDetail orderDetail = new OrderDetail();
            orderDetail.setOrder(order);
            orderDetail.setProduct(productRepository.getReferenceById(line.productId()));
            orderDetail.setQuantity(line.quantity());
            orderDetail.setUnitPrice(unitPrice);
            orderDetail.setLineTotal(lineTotal);
            orderDetails.add(orderDetail);
        }

        BigDecimal rawShippingFee = shippingFeeCalculator.calculateFee(request.getProvince(), totalWeightGrams, subtotal);
        VoucherService.VoucherApplication voucherApp = voucherService.claimForCheckout(
                request.getVoucherCode(), user.getUser_id(), subtotal, rawShippingFee);
        PriceBreakdown breakdown = pricingService.calculate(
                subtotal, voucherApp.productDiscount(), voucherApp.effectiveShippingFee());
        order.setVoucherCode(voucherApp.code());
        order.setSubtotal(breakdown.getSubtotal());
        order.setDiscount(breakdown.getDiscount());
        order.setShippingFee(breakdown.getShippingFee());
        order.setTax(breakdown.getTax());
        order.setGrandTotal(breakdown.getGrandTotal());
        order.setOrderDetails(orderDetails);

        orderRepository.save(order);
        orderDetailRepository.saveAll(orderDetails);
        voucherService.recordUsage(voucherApp.voucher(), userRef, order);
        recordHistory(order.getOrder_id(), null, OrderStatus.PENDING, user.getUser_id(), user.getUsername(), "Đặt hàng");

        if (selectiveCheckout) {
            cartItemRepository.deleteByUserIdAndIds(
                    user.getUser_id(),
                    cartItems.stream().map(CartItem::getCart_item_id).toList());
        } else {
            cartItemRepository.clearCartByUser(user.getUser_id());
        }

        String recipientEmail = (request.getEmail() != null && !request.getEmail().isBlank())
                ? request.getEmail().trim()
                : user.getEmail();
        String recipientName = shippingInformation.getRecipientName() != null
                ? shippingInformation.getRecipientName()
                : user.getUsername();
        eventPublisher.publishEvent(new OrderPlacedEvent(
                order.getOrder_id(),
                user.getUser_id(),
                recipientEmail,
                recipientName,
                order.getGrandTotal(),
                request.getPaymentType().name()));
        cacheEvictor.adminDashboardChanged();

        return order.getOrder_id();
    }

    private ShippingInformation resolveShippingInformation(Integer userId, OrderRequest request) {
        if (request.getAddressId() != null) {
            UserAddress saved = userAddressService.getOwnedAddress(userId, request.getAddressId());
            Ward ward = saved.getWard();
            Province province = ward.getProvinces();
            request.setProvince(province.getProvince_code());
            request.setWard(ward.getWard_code());

            return ShippingInformation.builder()
                    .recipientName(saved.getRecipientName())
                    .phoneNumber(saved.getPhoneNumber())
                    .streetAddress(saved.getStreetAddress())
                    .wardName(ward.getName())
                    .districtName(null)
                    .provinceName(province.getName())
                    .build();
        }

        if (isBlank(request.getProvince()) || isBlank(request.getWard())
                || isBlank(request.getName()) || isBlank(request.getPhone()) || isBlank(request.getAddress())) {
            throw new BusinessException("Vui lòng nhập đầy đủ thông tin địa chỉ nhận hàng");
        }

        Province province = provinceRepository.findById(request.getProvince())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tỉnh/thành phố"));
        Ward ward = wardRepository.findById(request.getWard())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phường/xã"));

        if (request.isSaveAddress()) {
            userAddressService.createAddress(userId, UserAddressRequest.builder()
                    .label(request.getAddressLabel())
                    .recipientName(request.getName().trim())
                    .phoneNumber(request.getPhone().trim())
                    .wardCode(ward.getWard_code())
                    .streetAddress(request.getAddress().trim())
                    .defaultAddress(false)
                    .build());
        }

        return ShippingInformation.builder()
                .recipientName(request.getName().trim())
                .phoneNumber(request.getPhone().trim())
                .streetAddress(request.getAddress().trim())
                .wardName(ward.getName())
                .districtName(null)
                .provinceName(province.getName())
                .build();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private String resolveRecipientEmail(Order order) {
        if (order.getPaymentMethod() != null && order.getPaymentMethod().getUser() != null) {
            return order.getPaymentMethod().getUser().getEmail();
        }
        return null;
    }

    private String resolveRecipientName(Order order) {
        if (order.getShippingInformation() != null && order.getShippingInformation().getRecipientName() != null) {
            return order.getShippingInformation().getRecipientName();
        }
        if (order.getPaymentMethod() != null && order.getPaymentMethod().getUser() != null) {
            return order.getPaymentMethod().getUser().getUsername();
        }
        return "Quý khách";
    }

    private String normalizeIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.trim();
        return trimmed.length() <= 64 ? trimmed : trimmed.substring(0, 64);
    }
}
