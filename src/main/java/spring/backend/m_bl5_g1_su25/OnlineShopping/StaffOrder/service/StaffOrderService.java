package spring.backend.m_bl5_g1_su25.OnlineShopping.StaffOrder.service;

import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;

import java.util.List;
import java.util.Optional;

@Service
public class StaffOrderService {
    private final OrderRepository orderRepository;

    public StaffOrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    // Lấy toàn bộ order
    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    // Lấy chi tiết order theo id
    public Optional<Order> getOrderById(Integer orderId) {
        return orderRepository.findById(orderId);
    }

    // Cập nhật trạng thái order
    public void updateOrderStatus(Integer orderId, OrderStatus newStatus) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found"));
        order.setStatus(newStatus);
        orderRepository.save(order);
    }
}
