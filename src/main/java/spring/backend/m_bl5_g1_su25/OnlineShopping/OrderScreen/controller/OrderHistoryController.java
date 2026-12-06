package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.InvalidOrderStateException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.TransactionService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Controller
@RequestMapping("/order")
@RequiredArgsConstructor
public class OrderHistoryController {

    private static final Set<String> SORT_FIELDS = Set.of("createdAt", "grandTotal", "status");

    private final OrderService orderService;
    private final TransactionService transactionService;

    /** "all", empty or an unknown value means no status filter. */
    private static OrderStatus parseStatus(String status) {
        if (status == null) {
            return null;
        }
        return Arrays.stream(OrderStatus.values())
                .filter(s -> s.name().equals(status))
                .findFirst()
                .orElse(null);
    }

    @GetMapping("/order-list")
    public String home(@RequestParam(required = false) String status,
                       @RequestParam(required = false)
                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
                       @RequestParam(required = false)
                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
                       @RequestParam(defaultValue = "0") int pageNo,
                       @RequestParam(defaultValue = "5") int pageSize,
                       @RequestParam(defaultValue = "createdAt") String orderBy,
                       @RequestParam(defaultValue = "true") boolean isDesc,
                       Model model,
                       @AuthenticationPrincipal CustomUserDetails currentUser) {

        if (currentUser == null) return "redirect:/authority/signin";
        int userId = currentUser.getUserId();

        orderBy = PageParams.sortField(orderBy, SORT_FIELDS, "createdAt");
        Pageable pageable = PageParams.of(pageNo, pageSize, orderBy, isDesc);

        Page<Order> orders = orderService.filterOrders(userId, parseStatus(status), startDate, endDate, pageable);

        model.addAttribute("orders", orders);
        model.addAttribute("currentPage", pageNo);
        model.addAttribute("totalPages", orders.getTotalPages());
        model.addAttribute("orderBy", orderBy);
        model.addAttribute("isDesc", isDesc);

        model.addAttribute("status", status);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("allStatus", OrderStatus.values());
        return "order/order-list";
    }

    @GetMapping("/order-list/{orderId}")
    public String summary(@PathVariable("orderId") Integer orderId,
                          @AuthenticationPrincipal CustomUserDetails currentUser,
                          Model model) {
        Order o = orderService.getOrderForUser(orderId, currentUser);
        List<OrderDetail> od = orderService.findOrderDetailByOrderId(orderId);
        Transaction trans = transactionService.findLatestSuccessByOrderId(orderId).orElse(null);

        model.addAttribute("order", o);
        model.addAttribute("orderDetails", od);
        model.addAttribute("trans", trans);
        model.addAttribute("statusHistory", orderService.getStatusHistory(orderId));

        model.addAttribute("originalPrice", o.getSubtotal());
        model.addAttribute("savings", o.getDiscount());
        model.addAttribute("storePickup", o.getShippingFee());
        model.addAttribute("tax", o.getTax());
        model.addAttribute("total", o.getGrandTotal());
        return "order/order-summary";
    }

    @PostMapping("/{orderId}/status")
    public String changeStatus(@PathVariable Integer orderId,
                               @RequestParam("status") OrderStatus status,
                               @RequestParam(value = "note", required = false) String note,
                               @RequestParam(value = "redirectTo", required = false) String redirectTo,
                               @AuthenticationPrincipal CustomUserDetails currentUser,
                               RedirectAttributes redirectAttributes) {
        boolean isDetail = "detail".equals(redirectTo);
        try {
            orderService.changeOrderStatus(orderId, status, currentUser, note);
            redirectAttributes.addFlashAttribute("success", "Cập nhật trạng thái thành công!");
        } catch (InvalidOrderStateException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return isDetail
                    ? "redirect:/order/order-list/" + orderId + "?result=fail"
                    : "redirect:/order/order-list?result=fail";
        }
        return isDetail
                ? "redirect:/order/order-list/" + orderId + "?result=success"
                : "redirect:/order/order-list?result=success";
    }
}
