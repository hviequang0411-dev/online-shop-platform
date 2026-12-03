package spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.dto.SalesStatisticsDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.SaleStatisticScreen.service.SalesStatisticsService;

/**
 * Endpoints:
 * - /staff/sales-statistics: View sales statistics (STAFF/ADMIN only)
 */
@Controller
@RequestMapping("/staff")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
public class SalesStatisticsController {
    private final SalesStatisticsService salesStatisticsService;

    @GetMapping("/sales-statistics")
    public String getSalesStatistics(Model model,
                                     @AuthenticationPrincipal CustomUserDetails currentUser,
                                     RedirectAttributes redirectAttributes) {
        try {
            SalesStatisticsDto statistics = salesStatisticsService.getSalesStatistics();
            model.addAttribute("totalRevenue", statistics.getTotalRevenue());
            model.addAttribute("totalOrders", statistics.getTotalOrders());
            model.addAttribute("totalProductsSold", statistics.getTotalProductsSold());
            model.addAttribute("averageOrderValue", statistics.getAverageOrderValue());
            model.addAttribute("topSellingProducts", statistics.getTopSellingProducts());
            model.addAttribute("loggedInUser", currentUser);
            return "staff/sales-statistics";
        } catch (Exception e) {
            System.err.println("Error loading sales statistics: " + e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Không thể tải dữ liệu thống kê: " + e.getMessage());
            return "redirect:/staff/staff-dashboard";
        }
    }
}
