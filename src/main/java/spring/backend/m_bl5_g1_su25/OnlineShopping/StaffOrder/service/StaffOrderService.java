package spring.backend.m_bl5_g1_su25.OnlineShopping.StaffOrder.service;

import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;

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

    // Lấy toàn bộ order
    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    // Lấy chi tiết order theo id
    public Optional<Order> getOrderById(Integer orderId) {
        return orderRepository.findByIdWithDetails(orderId);
    }

    // Cập nhật trạng thái order theo state machine
    public void updateOrderStatus(Integer orderId, OrderStatus newStatus, CustomUserDetails actor) {
        orderService.changeOrderStatus(orderId, newStatus, actor);
    }

    public void updateOrderStatus(Integer orderId, OrderStatus newStatus, CustomUserDetails actor, String note) {
        orderService.changeOrderStatus(orderId, newStatus, actor, note);
    }
}
