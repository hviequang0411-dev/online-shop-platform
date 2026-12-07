package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.dto.AdminDashboardSummaryDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.dto.AdminDashboardSummaryDto.LowStockItemDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.dto.AdminDashboardSummaryDto.RevenuePointDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.dto.TopSellingProductDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheNames;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class AdminDashboardService {

    private static final String VALID_PAID_FILTER =
            "o.payment_status = 'PAID' AND o.status NOT IN ('CANCELLED', 'RETURNED', 'REFUNDED')";

    @PersistenceContext
    private EntityManager entityManager;

    public String normalizeGranularity(String granularity) {
        if (granularity == null) {
            return "DAY";
        }
        return switch (granularity.trim().toUpperCase(Locale.ROOT)) {
            case "WEEK" -> "WEEK";
            case "MONTH" -> "MONTH";
            default -> "DAY";
        };
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNames.ADMIN_DASHBOARD, key = "#root.target.normalizeGranularity(#granularity)")
    public AdminDashboardSummaryDto getDashboard(String granularity) {
        String normalized = normalizeGranularity(granularity);

        Object[] orderAgg = (Object[]) entityManager.createNativeQuery("""
                SELECT
                    COALESCE(SUM(CASE WHEN %s THEN o.grand_total ELSE 0 END), 0) AS paid_revenue,
                    COALESCE(SUM(CASE WHEN %s THEN 1 ELSE 0 END), 0) AS paid_count,
                    COUNT(*) AS total_count,
                    COALESCE(SUM(CASE WHEN o.status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_count,
                    COALESCE(SUM(CASE WHEN o.status = 'CANCELLED' THEN 1 ELSE 0 END), 0) AS cancelled_count
                FROM `order` o
                """.formatted(VALID_PAID_FILTER, VALID_PAID_FILTER)).getSingleResult();

        BigDecimal paidRevenue = toBigDecimal(orderAgg[0]);
        long paidOrdersCount = toLong(orderAgg[1]);
        long totalOrdersCount = toLong(orderAgg[2]);
        long pendingOrdersCount = toLong(orderAgg[3]);
        long cancelledOrdersCount = toLong(orderAgg[4]);
        double cancelRate = totalOrdersCount > 0
                ? Math.round((cancelledOrdersCount * 1000.0) / totalOrdersCount) / 10.0
                : 0.0;

        Object[] stockAgg = (Object[]) entityManager.createNativeQuery("""
                SELECT
                    COALESCE(SUM(CASE WHEN p.quantity > 0 AND p.quantity <= GREATEST(p.min_quantity, 5) THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN p.quantity <= 0 THEN 1 ELSE 0 END), 0)
                FROM product p
                """).getSingleResult();
        long lowStockCount = toLong(stockAgg[0]);
        long outOfStockCount = toLong(stockAgg[1]);

        List<RevenuePointDto> series = loadRevenueSeries(normalized);
        List<TopSellingProductDto> topProducts = loadTopSellingProducts();
        List<LowStockItemDto> lowStockProducts = loadLowStockProducts();

        return AdminDashboardSummaryDto.builder()
                .paidRevenue(paidRevenue)
                .paidOrdersCount(paidOrdersCount)
                .totalOrdersCount(totalOrdersCount)
                .pendingOrdersCount(pendingOrdersCount)
                .cancelledOrdersCount(cancelledOrdersCount)
                .cancelRatePercent(cancelRate)
                .lowStockCount(lowStockCount)
                .outOfStockCount(outOfStockCount)
                .granularity(normalized)
                .series(series)
                .topProducts(topProducts)
                .lowStockProducts(lowStockProducts)
                .build();
    }

    private List<RevenuePointDto> loadRevenueSeries(String granularity) {
        String format;
        LocalDateTime since;
        LocalDateTime now = LocalDateTime.now();
        switch (granularity) {
            case "WEEK" -> {
                format = "%x-W%v";
                since = now.minusWeeks(12);
            }
            case "MONTH" -> {
                format = "%Y-%m";
                since = now.minusMonths(12);
            }
            default -> {
                format = "%Y-%m-%d";
                since = now.minusDays(30);
            }
        }

        Query q = entityManager.createNativeQuery("""
                SELECT DATE_FORMAT(COALESCE(o.paid_at, o.created_at), :fmt) AS bucket_label,
                       COALESCE(SUM(o.grand_total), 0) AS revenue,
                       COUNT(*) AS order_count
                FROM `order` o
                WHERE %s
                  AND COALESCE(o.paid_at, o.created_at) >= :since
                GROUP BY bucket_label
                ORDER BY bucket_label ASC
                """.formatted(VALID_PAID_FILTER));
        q.setParameter("fmt", format);
        q.setParameter("since", Timestamp.valueOf(since));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = q.getResultList();
        List<RevenuePointDto> points = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            points.add(RevenuePointDto.builder()
                    .label(row[0] != null ? row[0].toString() : "")
                    .revenue(toBigDecimal(row[1]))
                    .orderCount(toLong(row[2]))
                    .build());
        }
        return points;
    }

    private List<TopSellingProductDto> loadTopSellingProducts() {
        Query q = entityManager.createNativeQuery("""
                SELECT p.product_id,
                       p.name,
                       CASE WHEN p.sale_price > 0 AND p.sale_price < p.price THEN p.sale_price ELSE p.price END AS eff_price,
                       p.image_url,
                       COALESCE(SUM(od.quantity), 0) AS qty_sold
                FROM order_detail od
                JOIN `order` o ON o.order_id = od.order_id
                JOIN product p ON p.product_id = od.product_id
                WHERE %s
                GROUP BY p.product_id, p.name, eff_price, p.image_url
                ORDER BY qty_sold DESC, p.product_id ASC
                """.formatted(VALID_PAID_FILTER));
        q.setMaxResults(5);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = q.getResultList();
        List<TopSellingProductDto> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(TopSellingProductDto.builder()
                    .productId(((Number) row[0]).intValue())
                    .name((String) row[1])
                    .price(toBigDecimal(row[2]))
                    .imageUrl((String) row[3])
                    .salesCount((int) toLong(row[4]))
                    .build());
        }
        return result;
    }

    private List<LowStockItemDto> loadLowStockProducts() {
        Query q = entityManager.createNativeQuery("""
                SELECT p.product_id, p.name, p.sku, COALESCE(p.quantity, 0) AS qty, p.min_quantity
                FROM product p
                WHERE COALESCE(p.quantity, 0) <= GREATEST(p.min_quantity, 5)
                ORDER BY qty ASC, p.product_id ASC
                """);
        q.setMaxResults(10);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = q.getResultList();
        List<LowStockItemDto> items = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            items.add(LowStockItemDto.builder()
                    .productId(((Number) row[0]).intValue())
                    .name((String) row[1])
                    .sku((String) row[2])
                    .quantity((int) toLong(row[3]))
                    .minQuantity((int) toLong(row[4]))
                    .build());
        }
        return items;
    }

    private static BigDecimal toBigDecimal(Object val) {
        if (val == null) {
            return BigDecimal.ZERO;
        }
        if (val instanceof BigDecimal bd) {
            return bd;
        }
        if (val instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return new BigDecimal(val.toString());
    }

    private static long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : 0L;
    }
}
