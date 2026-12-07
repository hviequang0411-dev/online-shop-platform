package spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.dto.SalesStatisticsDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.dto.TopSellingProductDto;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SalesStatisticsService {
    private static final List<OrderStatus> EXCLUDED_STATUSES =
            List.of(OrderStatus.CANCELLED, OrderStatus.RETURNED, OrderStatus.REFUNDED);

    private final EntityManager entityManager;
    private final ProductRepository productRepository;

    public SalesStatisticsDto getSalesStatistics() {
        return SalesStatisticsDto.builder()
                .totalRevenue(getTotalRevenue())
                .totalOrders(getTotalOrders())
                .totalProductsSold(getTotalProductsSold())
                .averageOrderValue(getAverageOrderValue())
                .topSellingProducts(getTopSellingProducts())
                .build();
    }

    private Double getTotalRevenue() {
        Number result = entityManager
                .createQuery(
                        "SELECT COALESCE(SUM(o.grandTotal), 0) FROM Order o WHERE o.paymentStatus = :paid AND o.status NOT IN :excluded",
                        Number.class)
                .setParameter("paid", PaymentStatus.PAID)
                .setParameter("excluded", EXCLUDED_STATUSES)
                .getSingleResult();
        return result != null ? result.doubleValue() : 0.0;
    }

    private Integer getTotalOrders() {
        Long result = entityManager
                .createQuery(
                        "SELECT COUNT(o) FROM Order o WHERE o.paymentStatus = :paid AND o.status NOT IN :excluded",
                        Long.class)
                .setParameter("paid", PaymentStatus.PAID)
                .setParameter("excluded", EXCLUDED_STATUSES)
                .getSingleResult();
        return result != null ? result.intValue() : 0;
    }

    private Integer getTotalProductsSold() {
        Number result = entityManager
                .createQuery(
                        "SELECT COALESCE(SUM(od.quantity), 0) FROM OrderDetail od JOIN od.order o WHERE o.paymentStatus = :paid AND o.status NOT IN :excluded",
                        Number.class)
                .setParameter("paid", PaymentStatus.PAID)
                .setParameter("excluded", EXCLUDED_STATUSES)
                .getSingleResult();
        return result != null ? result.intValue() : 0;
    }

    private Double getAverageOrderValue() {
        Number result = entityManager
                .createQuery(
                        "SELECT COALESCE(AVG(o.grandTotal), 0) FROM Order o WHERE o.paymentStatus = :paid AND o.status NOT IN :excluded",
                        Number.class)
                .setParameter("paid", PaymentStatus.PAID)
                .setParameter("excluded", EXCLUDED_STATUSES)
                .getSingleResult();
        return result != null ? result.doubleValue() : 0.0;
    }

    private List<TopSellingProductDto> getTopSellingProducts() {
        List<Product> products = productRepository.findBestSeller(PageRequest.of(0, 5));
        return products.stream()
                .map(p -> TopSellingProductDto.builder()
                        .productId(p.getProduct_id())
                        .name(p.getName())
                        .price(p.getEffectivePrice() != null ? p.getEffectivePrice() : BigDecimal.ZERO)
                        .salesCount(p.getSoldCount())
                        .imageUrl(p.getImageUrl())
                        .build())
                .toList();
    }
}
