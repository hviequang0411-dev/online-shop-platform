package spring.backend.m_bl5_g1_su25.OnlineShopping.StaffDashBoardScreen.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.StaffDashBoardScreen.service.StaffDashboardService;

@Controller
@RequestMapping("/staff")
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
public class StaffDashboardController {
    @Autowired
    private StaffDashboardService staffDashboardService;

    @GetMapping("/staff-dashboard")
    public String staffDashboard(Model model, @AuthenticationPrincipal CustomUserDetails currentUser) {
        try {
            long ordersToday = staffDashboardService.countOrdersToday();
            long totalProducts = staffDashboardService.countAllProducts();
            long lowStockProducts = staffDashboardService.countLowStockProducts();
            long outOfStockProducts = staffDashboardService.countOutOfStockProducts();

            model.addAttribute("ordersToday", ordersToday);
            model.addAttribute("totalProducts", totalProducts);
            model.addAttribute("lowStockProducts", lowStockProducts);
            model.addAttribute("outOfStockProducts", outOfStockProducts);
            model.addAttribute("loggedInUser", currentUser);

        } catch (Exception e) {
            System.err.println("Error loading dashboard data: " + e.getMessage());
        }
        return "staff/staff-dashboard";
    }
}
