package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderStatusHistory;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderService {
    Page<Order> filterOrders(Integer userId,
                             OrderStatus status,
                             LocalDateTime startDate,
                             LocalDateTime endDate,
                             Pageable pageable);

    Order changeOrderStatus(Integer orderId, OrderStatus newStatus, CustomUserDetails actor);

    Order changeOrderStatus(Integer orderId, OrderStatus newStatus, CustomUserDetails actor, String note);

    Order changeOrderStatusBySystem(Integer orderId, OrderStatus newStatus, String note);

    boolean cancelUnpaidExpiredOrder(Integer orderId);

    void markPaid(Integer orderId);

    List<OrderStatusHistory> getStatusHistory(Integer orderId);

    Order getOrderForUser(Integer orderId, CustomUserDetails actor);

    Order findById(Integer orderId);

    List<OrderDetail> findOrderDetailByOrderId(Integer orderId);

    Integer checkout(OrderRequest request);
}
