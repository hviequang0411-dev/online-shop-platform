package spring.backend.m_bl5_g1_su25.OnlineShopping;

import jakarta.servlet.http.Cookie;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.test.web.servlet.MvcResult;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.entity.AuditLog;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.service.AuditLogService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.dto.AdminDashboardSummaryDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.dashboard.service.AdminDashboardService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.ShippingInformation;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderDetailRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository.PaymentRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.entity.ProductReview;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service.ProductReviewService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.service.UserService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminDashboardAndManagementIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AdminDashboardService adminDashboardService;

    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private UserService userService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductReviewService reviewService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderDetailRepository orderDetailRepository;

    @Autowired
    private CacheEvictor cacheEvictor;

    @Test
    void adminAndStaffEndpointsEnforceRoleMatrix() throws Exception {
        User customer = createCustomerUser("cust3g", "Password@123");
        User staff = createStaffUser("staff3g", "Password@123");
        User admin = createAdminUser("admin3g", "Password@123");

        Cookie custCookie = loginAndGetSessionCookie(customer.getUsername(), "Password@123", "10.40.0.1");
        Cookie staffCookie = loginAndGetSessionCookie(staff.getUsername(), "Password@123", "10.40.0.2");
        Cookie adminCookie = loginAndGetSessionCookie(admin.getUsername(), "Password@123", "10.40.0.3");

        List<String> adminOnlyPaths = List.of(
                "/admin/dashboard",
                "/admin/vouchers",
                "/admin/banners",
                "/admin/audit-logs",
                "/admin/reports/orders.xlsx");

        for (String path : adminOnlyPaths) {
            mockMvc.perform(get(path)).andExpect(status().is3xxRedirection());
            mockMvc.perform(get(path).cookie(custCookie)).andExpect(status().isForbidden());
            mockMvc.perform(get(path).cookie(staffCookie)).andExpect(status().isForbidden());
            mockMvc.perform(get(path).cookie(adminCookie)).andExpect(status().isOk());
        }

        mockMvc.perform(get("/admin/reviews")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/admin/reviews").cookie(custCookie)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/reviews").cookie(staffCookie)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/reviews").cookie(adminCookie)).andExpect(status().isOk());

        mockMvc.perform(get("/staff/orders").cookie(custCookie)).andExpect(status().isForbidden());
        mockMvc.perform(get("/staff/orders").cookie(staffCookie)).andExpect(status().isOk());
        mockMvc.perform(get("/staff/orders").cookie(adminCookie)).andExpect(status().isOk());
    }

    @Test
    void dashboardCountsOnlyPaidNonRefundedRevenueAndExcelExportMatches() throws Exception {
        User admin = createAdminUser("dashadmin", "Password@123");
        User customer = createCustomerUser("dashcust", "Password@123");
        Product lowStockProduct = createProduct("Low Stock Camera", new BigDecimal("450000"), 2);

        cacheEvictor.adminDashboardChanged();
        AdminDashboardSummaryDto before = adminDashboardService.getDashboard("DAY");

        Order paidOrder = createOrder(customer, lowStockProduct, OrderStatus.DELIVERED, PaymentStatus.PAID,
                new BigDecimal("450000.00"), LocalDateTime.now());
        createOrder(customer, lowStockProduct, OrderStatus.PENDING, PaymentStatus.UNPAID,
                new BigDecimal("200000.00"), LocalDateTime.now());
        createOrder(customer, lowStockProduct, OrderStatus.REFUNDED, PaymentStatus.REFUNDED,
                new BigDecimal("300000.00"), LocalDateTime.now());
        createOrder(customer, lowStockProduct, OrderStatus.CANCELLED, PaymentStatus.PAID,
                new BigDecimal("150000.00"), LocalDateTime.now());

        cacheEvictor.adminDashboardChanged();
        AdminDashboardSummaryDto after = adminDashboardService.getDashboard("DAY");

        BigDecimal revenueDelta = after.getPaidRevenue().subtract(before.getPaidRevenue());
        assertEquals(0, new BigDecimal("450000.00").compareTo(revenueDelta));
        assertEquals(before.getPaidOrdersCount() + 1, after.getPaidOrdersCount());
        assertEquals(before.getPendingOrdersCount() + 1, after.getPendingOrdersCount());
        assertEquals(before.getCancelledOrdersCount() + 1, after.getCancelledOrdersCount());
        assertTrue(after.getCancelRatePercent() > 0.0);
        assertTrue(after.getLowStockProducts().stream()
                .anyMatch(item -> lowStockProduct.getProduct_id().equals(item.getProductId())));

        Cookie adminCookie = loginAndGetSessionCookie(admin.getUsername(), "Password@123", "10.40.0.4");
        MvcResult excelResult = mockMvc.perform(get("/admin/reports/orders.xlsx")
                        .cookie(adminCookie)
                        .param("from", LocalDate.now().minusDays(1).toString())
                        .param("to", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("orders-report.xlsx")))
                .andReturn();

        byte[] xlsxBytes = excelResult.getResponse().getContentAsByteArray();
        assertTrue(xlsxBytes.length > 0);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(xlsxBytes))) {
            Sheet dailySheet = wb.getSheet("DoanhThuTheoNgay");
            Sheet detailSheet = wb.getSheet("ChiTietDonHang");
            assertNotNull(dailySheet);
            assertNotNull(detailSheet);
            assertTrue(detailSheet.getPhysicalNumberOfRows() >= 5);
            boolean foundPaidOrder = false;
            for (int r = 1; r <= detailSheet.getLastRowNum(); r++) {
                if (detailSheet.getRow(r) != null
                        && (int) detailSheet.getRow(r).getCell(0).getNumericCellValue() == paidOrder.getOrder_id()) {
                    foundPaidOrder = true;
                    assertEquals("Có", detailSheet.getRow(r).getCell(10).getStringCellValue());
                }
            }
            assertTrue(foundPaidOrder);
        }
    }

    @Test
    void auditLogsRecordAdminAndStaffActionsAndStaffOrderFilterPaginates() throws Exception {
        User admin = createAdminUser("auditadmin", "Password@123");
        User staff = createStaffUser("auditstaff", "Password@123");
        User targetUser = createCustomerUser("audittarget", "Password@123");
        Product product = createProduct("Audit Product", new BigDecimal("350000"), 12);

        userService.updateUserStatus(targetUser.getUser_id(), UserStatus.INACTIVE);
        userService.updateUserRole(targetUser.getUser_id(), Role.STAFF);

        Order order = createOrder(targetUser, product, OrderStatus.PENDING, PaymentStatus.UNPAID,
                new BigDecimal("350000.00"), LocalDateTime.now());
        orderService.changeOrderStatus(
                order.getOrder_id(),
                OrderStatus.CONFIRMED,
                new CustomUserDetails(
                        staff.getUser_id(), staff.getUsername(), staff.getEmail(),
                        staff.getPassword(), staff.getRole(), staff.getStatus(), false, true),
                "Xac nhan don test");

        // Create review on delivered order, then moderate via POST /admin/reviews/{id}/toggle-hidden
        Order deliveredOrder = createOrder(targetUser, product, OrderStatus.DELIVERED, PaymentStatus.PAID,
                new BigDecimal("350000.00"), LocalDateTime.now());
        ProductReview review = reviewService.submitReview(
                targetUser.getUser_id(), deliveredOrder.getOrder_id(), product.getProduct_id(),
                5, "Hay", "San pham tot", null);

        Cookie adminCookie = loginAndGetSessionCookie(admin.getUsername(), "Password@123", "10.40.0.5");

        String voucherCode = "AUD" + System.nanoTime() % 100000;
        mockMvc.perform(post("/admin/vouchers/save")
                        .with(csrf())
                        .cookie(adminCookie)
                        .param("code", voucherCode)
                        .param("type", "PERCENT")
                        .param("value", "15")
                        .param("minOrderAmount", "100000")
                        .param("perUserLimit", "1")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/admin/reviews/" + review.getReviewId() + "/toggle-hidden")
                        .with(csrf())
                        .cookie(adminCookie)
                        .param("hidden", "true"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(multipart("/admin/banners/save")
                        .with(csrf())
                        .cookie(adminCookie)
                        .param("title", "Khuyen mai 3G")
                        .param("imageUrl", "/uploads/sony_wh1000xm5.jpg")
                        .param("linkUrl", "/product/list")
                        .param("position", "HOME_HERO")
                        .param("sortOrder", "1")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection());

        assertAuditExists("USER_STATUS_UPDATE", "USER", String.valueOf(targetUser.getUser_id()));
        assertAuditExists("USER_ROLE_UPDATE", "USER", String.valueOf(targetUser.getUser_id()));
        assertAuditExists("ORDER_STATUS_UPDATE", "ORDER", String.valueOf(order.getOrder_id()));
        assertAuditExists("VOUCHER_CREATE", "VOUCHER", null);
        assertAuditExists("REVIEW_HIDE", "PRODUCT_REVIEW", String.valueOf(review.getReviewId()));
        assertAuditExists("BANNER_SAVE", "BANNER", null);

        mockMvc.perform(get("/admin/audit-logs")
                        .cookie(adminCookie)
                        .param("action", "ORDER_STATUS_UPDATE"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ORDER_STATUS_UPDATE")));

        mockMvc.perform(get("/guest"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Khuyen mai 3G")));

        // Staff order pagination + status filter
        mockMvc.perform(get("/staff/orders")
                        .cookie(adminCookie)
                        .param("status", "CONFIRMED")
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(String.valueOf(order.getOrder_id()))));
    }

    private void assertAuditExists(String action, String entityType, String entityId) {
        Page<AuditLog> page = auditLogService.search(action, entityType, null, null, null, 0, 20);
        assertFalse(page.isEmpty(), "Expected audit log for " + action + "/" + entityType);
        if (entityId != null) {
            assertTrue(page.getContent().stream().anyMatch(a -> entityId.equals(a.getEntityId())),
                    "Expected audit entityId=" + entityId + " for " + action);
        }
    }

    private Order createOrder(User buyer, Product product, OrderStatus status, PaymentStatus paymentStatus,
                              BigDecimal grandTotal, LocalDateTime paidAt) {
        return transactionTemplate.execute(tx -> {
            User managedUser = userRepository.findById(buyer.getUser_id()).orElseThrow();
            Customer customer = customerRepository.findById(buyer.getUser_id()).orElse(null);
            Product managedProduct = productRepository.findById(product.getProduct_id()).orElseThrow();

            Payment payment = paymentRepository.save(Payment.builder()
                    .paymentType(PaymentType.CASH_ON_DELIVERY)
                    .user(managedUser)
                    .build());

            Order order = Order.builder()
                    .customer(customer)
                    .paymentMethod(payment)
                    .status(status)
                    .paymentStatus(paymentStatus)
                    .paidAt(paymentStatus == PaymentStatus.PAID ? paidAt : null)
                    .subtotal(grandTotal)
                    .discount(BigDecimal.ZERO)
                    .shippingFee(BigDecimal.ZERO)
                    .tax(BigDecimal.ZERO)
                    .grandTotal(grandTotal)
                    .shippingAddress("123 Pho Hue, Ha Noi")
                    .shippingInformation(ShippingInformation.builder()
                            .recipientName("Test Admin Order")
                            .phoneNumber("0901234567")
                            .streetAddress("123 Pho Hue")
                            .wardName("Phuc Xa")
                            .districtName("Ba Dinh")
                            .provinceName("Ha Noi")
                            .build())
                    .build();
            Order saved = orderRepository.save(order);

            orderDetailRepository.save(OrderDetail.builder()
                    .order(saved)
                    .product(managedProduct)
                    .quantity(1)
                    .unitPrice(grandTotal)
                    .lineTotal(grandTotal)
                    .build());
            return saved;
        });
    }
}
