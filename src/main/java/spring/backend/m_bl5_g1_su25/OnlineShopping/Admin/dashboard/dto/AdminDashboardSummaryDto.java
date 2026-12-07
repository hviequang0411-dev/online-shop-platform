package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.dto.TopSellingProductDto;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminDashboardSummaryDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private BigDecimal paidRevenue;
    private long paidOrdersCount;
    private long totalOrdersCount;
    private long pendingOrdersCount;
    private long cancelledOrdersCount;
    private double cancelRatePercent;
    private long lowStockCount;
    private long outOfStockCount;
    private String granularity;
    private List<RevenuePointDto> series;
    private List<TopSellingProductDto> topProducts;
    private List<LowStockItemDto> lowStockProducts;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RevenuePointDto implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;

        private String label;
        private BigDecimal revenue;
        private long orderCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LowStockItemDto implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;

        private Integer productId;
        private String name;
        private String sku;
        private int quantity;
        private int minQuantity;
    }
}
