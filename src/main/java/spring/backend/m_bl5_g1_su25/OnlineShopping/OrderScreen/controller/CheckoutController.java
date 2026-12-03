package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;

import java.math.BigDecimal;

@Controller
@RequestMapping("/checkout")
@RequiredArgsConstructor
public class CheckoutController {

    private final OrderService orderService;
    private final CartItemService cartItemService;


    @Transactional
    @PostMapping("/create")
    public String createOrder(@ModelAttribute OrderRequest request,
                              @AuthenticationPrincipal CustomUserDetails currentUser) {

        if (currentUser == null) return "redirect:/authority/signin";
        int userId = currentUser.getUserId();

        request.setUserId(userId);

        Integer result = orderService.checkout(request);

        if(result == null){
            return "redirect:/checkout?result=fail";
        }
        if(request.getPaymentType() != PaymentType.CASH_ON_DELIVERY)
            return "redirect:/payment?orderId=" + result;

        return "redirect:/order/order-list/" + result + "?result=success";
    }



    @GetMapping("")
    public String home(Model model, @AuthenticationPrincipal CustomUserDetails currentUser) {

        if (currentUser == null) return "redirect:/authority/signin";
        int userId = currentUser.getUserId();

        // Tính toán giá trị giỏ hàng
        BigDecimal originalPrice = cartItemService.getCartTotalPrice(userId);
        BigDecimal savings = BigDecimal.ZERO; // chỗ này có thể sau này tính mã giảm giá
        BigDecimal storePickup = BigDecimal.ZERO; // phí lấy tại cửa hàng (nếu có)
        BigDecimal tax = originalPrice.multiply(new BigDecimal("0.08")); // thuế 8%

        BigDecimal total = originalPrice.subtract(savings)
                .add(storePickup)
                .add(tax);

        model.addAttribute("originalPrice", originalPrice);
        model.addAttribute("savings", savings);
        model.addAttribute("storePickup", storePickup);
        model.addAttribute("tax", tax);
        model.addAttribute("total", total);

        return "order/checkout";
    }



}
