package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.CheckoutQuoteResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.PricingService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.VoucherService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping.ShippingFeeCalculator;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.UserAddressService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/checkout")
@RequiredArgsConstructor
public class CheckoutQuoteController {

    private final CartItemService cartItemService;
    private final PricingService pricingService;
    private final ShippingFeeCalculator shippingFeeCalculator;
    private final VoucherService voucherService;
    private final UserAddressService userAddressService;

    @GetMapping("/quote")
    public CheckoutQuoteResponse quote(@RequestParam(required = false) String voucherCode,
                                       @RequestParam(required = false) String provinceCode,
                                       @RequestParam(required = false) Integer addressId,
                                       @RequestParam(required = false) List<Integer> cartItemIds,
                                       @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) {
            throw new AccessDeniedException("Bạn cần đăng nhập");
        }
        int userId = currentUser.getUserId();

        List<CartItem> items = cartItemService.getCartByUser(userId);
        if (cartItemIds != null && !cartItemIds.isEmpty()) {
            Set<Integer> allowedIds = items.stream().map(CartItem::getCart_item_id).collect(java.util.stream.Collectors.toSet());
            Set<Integer> requestedIds = new HashSet<>(cartItemIds);
            if (!allowedIds.containsAll(requestedIds)) {
                throw new AccessDeniedException("Sản phẩm được chọn không thuộc giỏ hàng của bạn");
            }
            items = items.stream().filter(i -> requestedIds.contains(i.getCart_item_id())).toList();
        }

        String resolvedProvince = provinceCode;
        if ((resolvedProvince == null || resolvedProvince.isBlank()) && addressId != null) {
            UserAddress saved = userAddressService.getOwnedAddress(userId, addressId);
            if (saved.getWard() != null && saved.getWard().getProvinces() != null) {
                resolvedProvince = saved.getWard().getProvinces().getProvince_code();
            }
        }

        BigDecimal subtotal = pricingService.sumSubtotal(items);
        int totalWeight = shippingFeeCalculator.calculateTotalWeightGrams(items);
        BigDecimal rawShipping = shippingFeeCalculator.calculateFee(resolvedProvince, totalWeight, subtotal);

        boolean valid = true;
        String message = null;
        String normalizedCode = null;
        BigDecimal discount = BigDecimal.ZERO;
        BigDecimal effectiveShipping = rawShipping;

        if (voucherCode != null && !voucherCode.isBlank()) {
            try {
                VoucherService.VoucherApplication app = voucherService.preview(voucherCode, userId, subtotal, rawShipping);
                discount = app.productDiscount();
                effectiveShipping = app.effectiveShippingFee();
                normalizedCode = app.code();
                message = "Đã áp dụng mã " + normalizedCode;
            } catch (BusinessException ex) {
                valid = false;
                message = ex.getMessage();
            }
        }

        PriceBreakdown breakdown = pricingService.calculate(subtotal, discount, effectiveShipping);
        return CheckoutQuoteResponse.builder()
                .valid(valid)
                .message(message)
                .voucherCode(normalizedCode)
                .subtotal(breakdown.getSubtotal())
                .discount(breakdown.getDiscount())
                .shippingFee(breakdown.getShippingFee())
                .tax(breakdown.getTax())
                .grandTotal(breakdown.getGrandTotal())
                .build();
    }
}
