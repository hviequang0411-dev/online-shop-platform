package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.TransactionDTO;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.PaymentService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.TransactionService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.metrics.ShopMetrics;

import java.math.BigDecimal;
import java.util.List;


@Controller
@RequestMapping("/payment")
@RequiredArgsConstructor
public class PaymentController {
    private final OrderService orderService;
    private final TransactionService transactionService;
    private final PaymentService paymentService;
    private final ShopMetrics shopMetrics;

    @GetMapping("")
    public String home(Model model,
                       @RequestParam("orderId") int orderId,
                       @RequestParam(value = "cardLast4", required = false) String cardLast4,
                       @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return "redirect:/authority/signin";
        int userId = currentUser.getUserId();

        Order order = orderService.getOrderForUser(orderId, currentUser);
        Payment payment = paymentService.findByOrderId(orderId);
        List<String> cardNumbers = transactionService.findCardLast4sByUserId(userId);

        Transaction trans = transactionService.findLatestByUserId(userId).orElse(null);
        if (cardLast4 != null && !cardLast4.isBlank()) {
            trans = transactionService.findLatestByUserIdAndCardLast4(userId, cardLast4).orElse(trans);
        }

        model.addAttribute("trans", trans);
        model.addAttribute("payment", payment);
        model.addAttribute("order", order);
        model.addAttribute("cardNumbers", cardNumbers);

        model.addAttribute("originalPrice", order.getSubtotal());
        model.addAttribute("savings", order.getDiscount());
        model.addAttribute("storePickup", order.getShippingFee());
        model.addAttribute("tax", order.getTax());
        model.addAttribute("total", order.getGrandTotal());
        return "payment/payment";
    }

    @PostMapping("/process")
    public String processPayment(@ModelAttribute TransactionDTO transaction,
                                 @AuthenticationPrincipal CustomUserDetails currentUser) {
        try {
            transactionService.createForUser(transaction, currentUser);
        } catch (RuntimeException ex) {
            shopMetrics.paymentFailed(ex);
            throw ex;
        }
        return "redirect:/order/order-list/" + transaction.getOrderId() + "?result=success";
    }
}
