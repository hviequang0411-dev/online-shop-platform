package spring.backend.m_bl5_g1_su25.OnlineShopping.StaffDashBoardScreen.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class StaffDashboardService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;

    public long countOrdersToday() {
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        LocalDateTime endOfDay = startOfDay.plusDays(1);
        return orderRepository.countOrdersBetween(startOfDay, endOfDay);
    }

    public long countAllProducts() {
        return productRepository.countAllProducts();
    }

    public long countLowStockProducts() {
        return productRepository.countDashboardLowStockProducts();
    }

    public long countOutOfStockProducts() {
        return productRepository.countOutOfStockProducts();
    }
}
