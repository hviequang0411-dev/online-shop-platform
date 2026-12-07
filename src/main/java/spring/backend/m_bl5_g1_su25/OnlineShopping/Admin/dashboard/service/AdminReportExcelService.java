package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.service;

import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminReportExcelService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final OrderRepository orderRepository;

    @Transactional(readOnly = true)
    public byte[] exportOrdersWorkbook(LocalDate from, LocalDate to) throws IOException {
        LocalDate effectiveTo = to != null ? to : LocalDate.now();
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(30);
        LocalDateTime start = effectiveFrom.atStartOfDay();
        LocalDateTime end = effectiveTo.plusDays(1).atStartOfDay().minusNanos(1);

        List<Order> orders = orderRepository.findOrdersInDateRange(start, end);

        Map<String, DailyTotal> dailyTotals = new LinkedHashMap<>();
        for (Order order : orders) {
            if (isNetPaid(order)) {
                LocalDateTime refTime = order.getPaidAt() != null ? order.getPaidAt() : order.getCreatedAt();
                String dayKey = DATE_FMT.format(refTime);
                dailyTotals.computeIfAbsent(dayKey, k -> new DailyTotal()).add(order.getGrandTotal());
            }
        }

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet summarySheet = workbook.createSheet("DoanhThuTheoNgay");
            Row summaryHeader = summarySheet.createRow(0);
            summaryHeader.createCell(0).setCellValue("Ngày");
            summaryHeader.createCell(1).setCellValue("Số đơn PAID hợp lệ");
            summaryHeader.createCell(2).setCellValue("Doanh thu ròng (VND)");

            int rowIdx = 1;
            BigDecimal grandPaidSum = BigDecimal.ZERO;
            long grandPaidCount = 0;
            for (Map.Entry<String, DailyTotal> entry : dailyTotals.entrySet()) {
                Row row = summarySheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(entry.getKey());
                row.createCell(1).setCellValue(entry.getValue().count);
                row.createCell(2).setCellValue(entry.getValue().revenue.doubleValue());
                grandPaidCount += entry.getValue().count;
                grandPaidSum = grandPaidSum.add(entry.getValue().revenue);
            }
            Row totalRow = summarySheet.createRow(rowIdx);
            totalRow.createCell(0).setCellValue("Tổng cộng");
            totalRow.createCell(1).setCellValue(grandPaidCount);
            totalRow.createCell(2).setCellValue(grandPaidSum.doubleValue());

            Sheet ordersSheet = workbook.createSheet("ChiTietDonHang");
            String[] headers = {
                "Mã đơn", "Ngày tạo", "Khách hàng", "Trạng thái đơn", "Thanh toán",
                "Tạm tính", "Giảm giá", "Phí vận chuyển", "Thuế", "Tổng thanh toán", "Tính doanh thu ròng"
            };
            Row orderHeader = ordersSheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = orderHeader.createCell(i);
                cell.setCellValue(headers[i]);
            }

            int oRow = 1;
            for (Order order : orders) {
                Row row = ordersSheet.createRow(oRow++);
                String username = order.getCustomer() != null && order.getCustomer().getUser() != null
                        ? order.getCustomer().getUser().getUsername()
                        : (order.getPaymentMethod() != null && order.getPaymentMethod().getUser() != null
                                ? order.getPaymentMethod().getUser().getUsername()
                                : "");
                row.createCell(0).setCellValue(order.getOrder_id());
                row.createCell(1).setCellValue(order.getCreatedAt() != null ? DATETIME_FMT.format(order.getCreatedAt()) : "");
                row.createCell(2).setCellValue(username);
                row.createCell(3).setCellValue(order.getStatus().getLabel());
                row.createCell(4).setCellValue(order.getPaymentStatus().getLabel());
                row.createCell(5).setCellValue(order.getSubtotal().doubleValue());
                row.createCell(6).setCellValue(order.getDiscount().doubleValue());
                row.createCell(7).setCellValue(order.getShippingFee().doubleValue());
                row.createCell(8).setCellValue(order.getTax().doubleValue());
                row.createCell(9).setCellValue(order.getGrandTotal().doubleValue());
                row.createCell(10).setCellValue(isNetPaid(order) ? "Có" : "Không");
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private boolean isNetPaid(Order order) {
        return order.getPaymentStatus() == PaymentStatus.PAID
                && order.getStatus() != OrderStatus.CANCELLED
                && order.getStatus() != OrderStatus.RETURNED
                && order.getStatus() != OrderStatus.REFUNDED;
    }

    private static final class DailyTotal {
        long count = 0;
        BigDecimal revenue = BigDecimal.ZERO;

        void add(BigDecimal amount) {
            count++;
            if (amount != null) {
                revenue = revenue.add(amount);
            }
        }
    }
}
