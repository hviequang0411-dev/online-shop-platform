package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.repository.CartItemRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.ShippingInformation;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.EmptyCartException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.OutOfStockException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.*;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository.PaymentRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Province;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Ward;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService{
    private final CartItemService cartItemService;

    private final OrderRepository orderRepository;
    private final OrderDetailRepository orderDetailRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final ProvinceRepository provinceRepository;
    private final WardRepository wardRepository;
    private final ProductRepository productRepository;
    private final CartItemRepository cartItemRepository;


    @Override
    public Page<Order> filterOrders(Integer userId,
                                    OrderStatus status,
                                    LocalDateTime startDate,
                                    LocalDateTime endDate,
                                    Pageable pageable) {
        return orderRepository.findOrdersByFilters(userId, status, startDate, endDate, pageable);
    }

    @Override
    public Order changeOrderStatus(Integer orderId, OrderStatus newStatus) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));
        order.setStatus(newStatus);
        return orderRepository.save(order);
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
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng"));

        Province province = provinceRepository.findById(request.getProvince())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tỉnh/thành phố"));

        Ward ward = wardRepository.findById(request.getWard())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phường/xã"));

        List<CartItem> cartItems = cartItemService.getCartByUser(user.getUser_id());
        if (cartItems.isEmpty()) {
            throw new EmptyCartException("Giỏ hàng của bạn đang trống!");
        }

        // Snapshot item IDs & quantities sorted by product ID to prevent lock deadlocks
        List<CartItem> sortedItems = cartItems.stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getProduct_id()))
                .toList();

        record LineSnapshot(Integer productId, String productName, BigDecimal price, int quantity) {}
        List<LineSnapshot> snapshots = sortedItems.stream()
                .map(item -> {
                    if (item.getQuantity() == null || item.getQuantity() <= 0) {
                        throw new BusinessException("Số lượng sản phẩm không hợp lệ");
                    }
                    Product product = item.getProduct();
                    return new LineSnapshot(product.getProduct_id(), product.getName(), product.getPrice(), item.getQuantity());
                })
                .toList();

        // Atomically deduct stock for every item; throw OutOfStockException to trigger full rollback
        for (LineSnapshot line : snapshots) {
            int updated = productRepository.deductStock(line.productId(), line.quantity());
            if (updated == 0) {
                throw new OutOfStockException("Sản phẩm '" + line.productName() + "' không đủ tồn kho");
            }
        }

        User userRef = userRepository.getReferenceById(user.getUser_id());

        Payment payment = new Payment();
        payment.setPaymentType(request.getPaymentType());
        payment.setUser(userRef);
        paymentRepository.save(payment);

        ShippingInformation shippingInformation = new ShippingInformation();
        shippingInformation.setRecipientName(request.getName());
        shippingInformation.setPhoneNumber(request.getPhone());
        shippingInformation.setProvinceName(province.getName());
        shippingInformation.setWardName(ward.getName());
        shippingInformation.setDistrictName("District");
        shippingInformation.setStreetAddress(request.getAddress());

        Order order = new Order();
        order.setShippingInformation(shippingInformation);
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentMethod(payment);
        order.setCreatedAt(LocalDateTime.now());
        order.setUpdatedAt(LocalDateTime.now());
        order.setShippingAddress(shippingInformation.getStreetAddress());
        order.setTotal(0.0);
        orderRepository.save(order);

        double total = 0.0;
        Set<OrderDetail> orderDetails = new HashSet<>();
        for (LineSnapshot line : snapshots) {
            double itemTotal = line.quantity() * line.price().doubleValue();
            total += itemTotal;

            OrderDetail orderDetail = new OrderDetail();
            orderDetail.setOrder(order);
            orderDetail.setProduct(productRepository.getReferenceById(line.productId()));
            orderDetail.setQuantity(line.quantity());
            orderDetail.setTotalPrice(line.price());
            orderDetails.add(orderDetail);
        }

        order.setOrderDetails(orderDetails);
        order.setTotal(total);
        orderRepository.save(order);
        orderDetailRepository.saveAll(orderDetails);

        cartItemRepository.clearCartByUser(user.getUser_id());

        return order.getOrder_id();
    }
}
