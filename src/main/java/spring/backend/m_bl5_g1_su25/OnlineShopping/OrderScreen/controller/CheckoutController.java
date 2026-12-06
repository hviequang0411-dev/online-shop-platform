package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.controller;

import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.PricingService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping.ShippingFeeCalculator;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.UserAddressService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.metrics.ShopMetrics;

import java.math.BigDecimal;
import java.util.List;

@Controller
@RequestMapping("/checkout")
@RequiredArgsConstructor
public class CheckoutController {

    private final OrderService orderService;
    private final CartItemService cartItemService;
    private final PricingService pricingService;
    private final ShippingFeeCalculator shippingFeeCalculator;
    private final UserAddressService userAddressService;
    private final ShopMetrics shopMetrics;

    @PostMapping("/create")
    public String createOrder(@ModelAttribute OrderRequest request,
                              @AuthenticationPrincipal CustomUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        request.setUserId(currentUser.getUserId());

        Timer.Sample checkoutTimer = shopMetrics.startCheckout();
        try {
            Integer orderId = orderService.checkout(request);
            shopMetrics.checkoutSucceeded(checkoutTimer, request.getPaymentType());
            if (request.getPaymentType() != PaymentType.CASH_ON_DELIVERY) {
                return "redirect:/payment?orderId=" + orderId;
            }
            return "redirect:/order/order-list/" + orderId + "?result=success";
        } catch (BusinessException | ResourceNotFoundException | OptimisticLockingFailureException ex) {
            shopMetrics.checkoutFailed(checkoutTimer, ex);
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/checkout?result=fail";
        } catch (RuntimeException ex) {
            shopMetrics.checkoutFailed(checkoutTimer, ex);
            throw ex;
        }
    }

    @GetMapping("")
    public String home(Model model, @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        int userId = currentUser.getUserId();

        List<UserAddress> savedAddresses = userAddressService.getAddressesForUser(userId);
        UserAddress defaultAddress = savedAddresses.stream().filter(UserAddress::isDefault).findFirst()
                .orElse(savedAddresses.isEmpty() ? null : savedAddresses.get(0));

        List<CartItem> cartItems = cartItemService.getCartByUser(userId);
        BigDecimal subtotal = pricingService.sumSubtotal(cartItems);
        int totalWeight = shippingFeeCalculator.calculateTotalWeightGrams(cartItems);
        String defaultProvince = (defaultAddress != null && defaultAddress.getWard() != null
                && defaultAddress.getWard().getProvinces() != null)
                ? defaultAddress.getWard().getProvinces().getProvince_code()
                : null;
        BigDecimal shippingFee = shippingFeeCalculator.calculateFee(defaultProvince, totalWeight, subtotal);
        PriceBreakdown breakdown = pricingService.calculate(subtotal, BigDecimal.ZERO, shippingFee);

        model.addAttribute("savedAddresses", savedAddresses);
        model.addAttribute("defaultAddress", defaultAddress);
        model.addAttribute("originalPrice", breakdown.getSubtotal());
        model.addAttribute("savings", breakdown.getDiscount());
        model.addAttribute("storePickup", breakdown.getShippingFee());
        model.addAttribute("tax", breakdown.getTax());
        model.addAttribute("total", breakdown.getGrandTotal());

        return "order/checkout";
    }
}
