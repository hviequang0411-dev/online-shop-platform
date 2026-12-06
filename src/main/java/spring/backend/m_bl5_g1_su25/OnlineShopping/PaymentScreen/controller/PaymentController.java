package spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.dto.VnPayIpnResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Transaction;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway.VnPayGateway;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.PaymentService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.service.TransactionService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.metrics.ShopMetrics;

import java.util.Map;

@Controller
@RequiredArgsConstructor
public class PaymentController {
    private final OrderService orderService;
    private final TransactionService transactionService;
    private final PaymentService paymentService;
    private final VnPayGateway vnPayGateway;
    private final ShopMetrics shopMetrics;

    @GetMapping("/payment")
    public String home(Model model,
                       @RequestParam("orderId") int orderId,
                       @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return "redirect:/authority/signin";

        Order order = orderService.getOrderForUser(orderId, currentUser);
        Payment payment = paymentService.findByOrderId(orderId);
        Transaction trans = transactionService.findLatestSuccessByOrderId(orderId).orElse(null);

        model.addAttribute("trans", trans);
        model.addAttribute("payment", payment);
        model.addAttribute("order", order);
        model.addAttribute("vnpayEnabled", vnPayGateway.isEnabled());

        model.addAttribute("originalPrice", order.getSubtotal());
        model.addAttribute("savings", order.getDiscount());
        model.addAttribute("storePickup", order.getShippingFee());
        model.addAttribute("tax", order.getTax());
        model.addAttribute("total", order.getGrandTotal());
        return "payment/payment";
    }

    @PostMapping("/payment/vnpay/create")
    public String initiateVnPay(@RequestParam("orderId") int orderId,
                                HttpServletRequest request,
                                @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return "redirect:/authority/signin";
        try {
            Order order = orderService.getOrderForUser(orderId, currentUser);
            if (order.getStatus() != OrderStatus.PENDING) {
                throw new BusinessException("Chỉ có thể thanh toán đơn hàng đang chờ xử lý");
            }
            if (order.getPaymentStatus() == PaymentStatus.PAID) {
                return "redirect:/order/order-list/" + orderId + "?result=success";
            }
            String paymentUrl = vnPayGateway.createPaymentUrl(order, request.getRemoteAddr());
            return "redirect:" + paymentUrl;
        } catch (RuntimeException ex) {
            shopMetrics.paymentFailed(ex);
            throw ex;
        }
    }

    /** Display-only return endpoint: never mutates order/transaction state (IPN is the source of truth). */
    @GetMapping("/payment/vnpay/return")
    public String vnPayReturn(@RequestParam Map<String, String> params, Model model) {
        boolean signatureValid = vnPayGateway.verifySignature(params);
        String responseCode = params.get("vnp_ResponseCode");
        boolean paymentSuccess = signatureValid && "00".equals(responseCode);
        Integer orderId = VnPayGateway.extractOrderId(params.get("vnp_TxnRef"));

        model.addAttribute("signatureValid", signatureValid);
        model.addAttribute("paymentSuccess", paymentSuccess);
        model.addAttribute("responseCode", responseCode);
        model.addAttribute("orderId", orderId);
        model.addAttribute("txnRef", params.get("vnp_TxnRef"));
        model.addAttribute("transactionNo", params.get("vnp_TransactionNo"));
        return "payment/vnpay-return";
    }

    @GetMapping("/api/payment/vnpay/ipn")
    @ResponseBody
    public VnPayIpnResponse vnPayIpn(@RequestParam Map<String, String> params) {
        return transactionService.processVnPayIpn(params);
    }
}
