package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.dto.AdminDashboardSummaryDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.service.AdminDashboardService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.service.AdminReportExcelService;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;
    private final AdminReportExcelService excelService;

    @GetMapping("/dashboard")
    public String dashboard(
            @RequestParam(defaultValue = "DAY") String granularity,
            Model model) {
        String normalized = dashboardService.normalizeGranularity(granularity);
        AdminDashboardSummaryDto summary = dashboardService.getDashboard(normalized);

        List<String> chartLabels = summary.getSeries().stream()
                .map(AdminDashboardSummaryDto.RevenuePointDto::getLabel)
                .toList();
        List<BigDecimal> chartRevenues = summary.getSeries().stream()
                .map(AdminDashboardSummaryDto.RevenuePointDto::getRevenue)
                .toList();
        List<Long> chartOrderCounts = summary.getSeries().stream()
                .map(AdminDashboardSummaryDto.RevenuePointDto::getOrderCount)
                .toList();

        model.addAttribute("summary", summary);
        model.addAttribute("granularity", normalized);
        model.addAttribute("chartLabels", chartLabels);
        model.addAttribute("chartRevenues", chartRevenues);
        model.addAttribute("chartOrderCounts", chartOrderCounts);
        model.addAttribute("defaultToDate", LocalDate.now());
        model.addAttribute("defaultFromDate", LocalDate.now().minusDays(30));
        return "admin/dashboard";
    }

    @GetMapping("/reports/orders.xlsx")
    public ResponseEntity<byte[]> exportOrdersExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to)
            throws IOException {
        byte[] content = excelService.exportOrdersWorkbook(from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"orders-report.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(content);
    }
}
