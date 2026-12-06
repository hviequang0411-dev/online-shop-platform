package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.controller;

import io.micrometer.core.instrument.Timer;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.controller.CartController;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.OrderRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.PricingService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.VoucherService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping.ShippingFeeCalculator;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.gateway.VnPayGateway;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.UserAddressService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.metrics.ShopMetrics;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/checkout")
@RequiredArgsConstructor
public class CheckoutController {

    private final OrderService orderService;
    private final CartItemService cartItemService;
    private final PricingService pricingService;
    private final ShippingFeeCalculator shippingFeeCalculator;
    private final VoucherService voucherService;
    private final VnPayGateway vnPayGateway;
    private final UserAddressService userAddressService;
    private final ShopMetrics shopMetrics;

    @PostMapping("/create")
    public String createOrder(@ModelAttribute OrderRequest request,
                              @AuthenticationPrincipal CustomUserDetails currentUser,
                              HttpSession session,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        request.setUserId(currentUser.getUserId());
        if ((request.getVoucherCode() == null || request.getVoucherCode().isBlank())
                && session != null) {
            Object sessionVoucher = session.getAttribute(CartController.SESSION_VOUCHER_KEY);
            if (sessionVoucher instanceof String code && !code.isBlank()) {
                request.setVoucherCode(code);
            }
        }

        Timer.Sample checkoutTimer = shopMetrics.startCheckout();
        try {
            Integer orderId = orderService.checkout(request);
            shopMetrics.checkoutSucceeded(checkoutTimer, request.getPaymentType());
            if (session != null) {
                session.removeAttribute(CartController.SESSION_VOUCHER_KEY);
            }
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
    public String home(@RequestParam(required = false) List<Integer> cartItemIds,
                       Model model,
                       HttpSession session,
                       @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        int userId = currentUser.getUserId();

        List<UserAddress> savedAddresses = userAddressService.getAddressesForUser(userId);
        UserAddress defaultAddress = savedAddresses.stream().filter(UserAddress::isDefault).findFirst()
                .orElse(savedAddresses.isEmpty() ? null : savedAddresses.get(0));

        List<CartItem> cartItems = cartItemService.getCartByUser(userId);
        Set<Integer> selectedCartItemIds = null;
        if (cartItemIds != null && !cartItemIds.isEmpty()) {
            Set<Integer> ownedIds = cartItems.stream()
                    .map(CartItem::getCart_item_id)
                    .collect(Collectors.toSet());
            Set<Integer> requestedSet = new LinkedHashSet<>(cartItemIds);
            if (!ownedIds.containsAll(requestedSet)) {
                throw new AccessDeniedException("Sản phẩm được chọn không thuộc giỏ hàng của bạn");
            }
            cartItems = cartItems.stream()
                    .filter(item -> requestedSet.contains(item.getCart_item_id()))
                    .toList();
            selectedCartItemIds = requestedSet;
        }
        BigDecimal subtotal = pricingService.sumSubtotal(cartItems);
        int totalWeight = shippingFeeCalculator.calculateTotalWeightGrams(cartItems);
        String defaultProvince = (defaultAddress != null && defaultAddress.getWard() != null
                && defaultAddress.getWard().getProvinces() != null)
                ? defaultAddress.getWard().getProvinces().getProvince_code()
                : null;
        BigDecimal rawShipping = shippingFeeCalculator.calculateFee(defaultProvince, totalWeight, subtotal);

        String appliedVoucherCode = session != null
                ? (String) session.getAttribute(CartController.SESSION_VOUCHER_KEY)
                : null;
        BigDecimal discount = BigDecimal.ZERO;
        BigDecimal effectiveShipping = rawShipping;
        if (appliedVoucherCode != null && !appliedVoucherCode.isBlank()) {
            try {
                VoucherService.VoucherApplication app = voucherService.preview(
                        appliedVoucherCode, userId, subtotal, rawShipping);
                discount = app.productDiscount();
                effectiveShipping = app.effectiveShippingFee();
                appliedVoucherCode = app.code();
            } catch (BusinessException ex) {
                session.removeAttribute(CartController.SESSION_VOUCHER_KEY);
                model.addAttribute("voucherWarning", ex.getMessage());
                appliedVoucherCode = null;
            }
        }
        PriceBreakdown breakdown = pricingService.calculate(subtotal, discount, effectiveShipping);

        model.addAttribute("savedAddresses", savedAddresses);
        model.addAttribute("defaultAddress", defaultAddress);
        model.addAttribute("selectedCartItemIds", selectedCartItemIds);
        model.addAttribute("appliedVoucherCode", appliedVoucherCode);
        model.addAttribute("vnpayEnabled", vnPayGateway.isEnabled());
        model.addAttribute("idempotencyKey", UUID.randomUUID().toString());
        model.addAttribute("originalPrice", breakdown.getSubtotal());
        model.addAttribute("savings", breakdown.getDiscount());
        model.addAttribute("storePickup", breakdown.getShippingFee());
        model.addAttribute("tax", breakdown.getTax());
        model.addAttribute("total", breakdown.getGrandTotal());

        return "order/checkout";
    }
}
