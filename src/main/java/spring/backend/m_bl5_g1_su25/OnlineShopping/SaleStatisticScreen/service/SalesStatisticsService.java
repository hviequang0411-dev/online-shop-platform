package spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.dto.SalesStatisticsDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.dto.TopSellingProductDto;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SalesStatisticsService {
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
                .createQuery("SELECT COALESCE(SUM(o.grandTotal), 0) FROM Order o", Number.class)
                .getSingleResult();
        return result != null ? result.doubleValue() : 0.0;
    }

    private Integer getTotalOrders() {
        Long result = entityManager
                .createQuery("SELECT COUNT(o) FROM Order o", Long.class)
                .getSingleResult();
        return result != null ? result.intValue() : 0;
    }

    private Integer getTotalProductsSold() {
        Number result = entityManager
                .createQuery("SELECT COALESCE(SUM(p.soldCount), 0) FROM Product p", Number.class)
                .getSingleResult();
        return result != null ? result.intValue() : 0;
    }

    private Double getAverageOrderValue() {
        Number result = entityManager
                .createQuery("SELECT COALESCE(AVG(o.grandTotal), 0) FROM Order o", Number.class)
                .getSingleResult();
        return result != null ? result.doubleValue() : 0.0;
    }

    private List<TopSellingProductDto> getTopSellingProducts() {
        List<Product> products = productRepository.findBestSeller(PageRequest.of(0, 5));
        return products.stream()
                .map(p -> TopSellingProductDto.builder()
                        .productId(p.getProduct_id())
                        .name(p.getName())
                        .price(p.getPrice() != null ? p.getPrice() : BigDecimal.ZERO)
                        .salesCount(p.getSoldCount())
                        .imageUrl(p.getImageUrl())
                        .build())
                .toList();
    }
}
