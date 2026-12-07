package spring.backend.m_bl5_g1_su25.OnlineShopping.StaffOrder.service;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

import java.util.List;
import java.util.Optional;

@Service
public class StaffOrderService {
    private final OrderRepository orderRepository;
    private final OrderService orderService;

    public StaffOrderService(OrderRepository orderRepository, OrderService orderService) {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
    }

    @Transactional(readOnly = true)
    public Page<Order> getOrders(OrderStatus status, PaymentStatus paymentStatus, int page, int size) {
        return orderRepository.findAllForStaff(status, paymentStatus, PageParams.of(page, size));
    }

    @Transactional(readOnly = true)
    public List<Order> getAllOrders() {
        return orderRepository.findAllForStaff(null, null, PageParams.of(0, PageParams.MAX_PAGE_SIZE)).getContent();
    }

    public Optional<Order> getOrderById(Integer orderId) {
        return orderRepository.findByIdWithDetails(orderId);
    }

    public void updateOrderStatus(Integer orderId, OrderStatus newStatus, CustomUserDetails actor) {
        orderService.changeOrderStatus(orderId, newStatus, actor);
    }

    public void updateOrderStatus(Integer orderId, OrderStatus newStatus, CustomUserDetails actor, String note) {
        orderService.changeOrderStatus(orderId, newStatus, actor, note);
    }
}
