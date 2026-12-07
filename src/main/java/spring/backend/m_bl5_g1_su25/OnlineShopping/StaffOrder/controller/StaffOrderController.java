package spring.backend.m_bl5_g1_su25.OnlineShopping.StaffOrder.controller;

import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.InvalidOrderStateException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.StaffOrder.service.StaffOrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

@Controller
@RequestMapping("/staff/orders")
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
public class StaffOrderController {

    private final StaffOrderService staffOrderService;
    private final OrderService orderService;

    public StaffOrderController(StaffOrderService staffOrderService, OrderService orderService) {
        this.staffOrderService = staffOrderService;
        this.orderService = orderService;
    }

    @GetMapping
    public String listOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Model model) {
        int safePage = PageParams.page(page);
        int safeSize = PageParams.size(size);
        Page<Order> orderPage = staffOrderService.getOrders(status, paymentStatus, safePage, safeSize);
        model.addAttribute("orderPage", orderPage);
        model.addAttribute("orders", orderPage.getContent());
        model.addAttribute("currentPage", safePage);
        model.addAttribute("totalPages", orderPage.getTotalPages());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedPaymentStatus", paymentStatus);
        model.addAttribute("allStatuses", OrderStatus.values());
        model.addAttribute("allPaymentStatuses", PaymentStatus.values());
        return "staff-order/staff-order-list";
    }

    @GetMapping("/detail/{id}")
    public String orderDetail(@PathVariable("id") Integer id, Model model) {
        Order order = staffOrderService.getOrderById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
        model.addAttribute("order", order);
        model.addAttribute("statusHistory", orderService.getStatusHistory(id));
        model.addAttribute("nextStatuses", order.getStatus().nextStatuses());
        return "staff-order/staff-order-detail";
    }

    @PostMapping("/{id}/status")
    public String updateOrderStatus(@PathVariable("id") Integer id,
                                    @RequestParam("status") OrderStatus status,
                                    @RequestParam(value = "note", required = false) String note,
                                    @RequestParam(value = "redirectTo", required = false) String redirectTo,
                                    @AuthenticationPrincipal CustomUserDetails currentUser,
                                    RedirectAttributes redirectAttributes) {
        try {
            staffOrderService.updateOrderStatus(id, status, currentUser, note);
            redirectAttributes.addFlashAttribute("success", "Cập nhật trạng thái đơn hàng thành công");
        } catch (InvalidOrderStateException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        if ("detail".equals(redirectTo)) {
            return "redirect:/staff/orders/detail/" + id;
        }
        return "redirect:/staff/orders";
    }
}
