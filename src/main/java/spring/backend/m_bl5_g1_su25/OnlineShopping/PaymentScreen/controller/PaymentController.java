package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.PaymentService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.TransactionService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.util.List;


@Controller
@RequestMapping("/payment")
@RequiredArgsConstructor
public class PaymentController {
    private final OrderService orderService;
    private final TransactionService transactionService;
    private final PaymentService paymentService;

    @GetMapping("")
    public String home(Model model,
                       @RequestParam("orderId") int orderId,
                       @RequestParam(value = "cardNumber", required = false) String cardNumber,
                       @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return "redirect:/authority/signin";
        int userId = currentUser.getUserId();

        Order order = orderService.findById(orderId);
        if (order == null) {
            throw new ResourceNotFoundException("Không tìm thấy đơn hàng cần thực hiện");
        }
        Payment payment = paymentService.findByOrderId(orderId);
        List<String> cardNumbers = transactionService.findCardNumbersByUserId(userId);

        Transaction trans = transactionService.findLatestByUserId(userId).orElse(null);
        if (cardNumber != null && !cardNumber.isBlank()) {
            trans = transactionService.findLatestByUserIdAndCardNumber(userId, cardNumber).orElse(trans);
        }

        model.addAttribute("trans", trans);
        model.addAttribute("payment", payment);
        model.addAttribute("order", order);
        model.addAttribute("cardNumbers", cardNumbers);

        BigDecimal originalPrice = BigDecimal.valueOf(order.getTotal());
        BigDecimal savings = BigDecimal.ZERO;
        BigDecimal storePickup = BigDecimal.ZERO;
        BigDecimal tax = originalPrice.multiply(new BigDecimal("0.08"));
        BigDecimal total = originalPrice.add(tax);

        model.addAttribute("originalPrice", originalPrice);
        model.addAttribute("savings", savings);
        model.addAttribute("storePickup", storePickup);
        model.addAttribute("tax", tax);
        model.addAttribute("total", total);
        return "payment/payment";
    }
}
