package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.controller;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.PricingService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.VoucherService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping.ShippingFeeCalculator;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.UserAddressService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/cart")
@RequiredArgsConstructor
public class CartController {

    public static final String SESSION_VOUCHER_KEY = "APPLIED_VOUCHER_CODE";

    private final CartItemService cartItemService;
    private final ProductService productService;
    private final PricingService pricingService;
    private final ShippingFeeCalculator shippingFeeCalculator;
    private final VoucherService voucherService;
    private final UserAddressService userAddressService;

    @GetMapping("/product/{productId}")
    public String productDetail(@PathVariable Integer productId, Model model) {
        Product product = productService.findById(productId).orElse(null);
        if (product == null) {
            return "error/404";
        }

        List<Integer> categoryIds = product.getCategories().stream()
                .map(Category::getCategory_id)
                .collect(Collectors.toList());

        Pageable pageable = PageRequest.of(0, 5);
        List<Product> relatedProducts = categoryIds.isEmpty() ? List.of() : productService
                .findByCategoryIds(categoryIds, pageable)
                .getContent()
                .stream()
                .filter(p -> !p.getProduct_id().equals(product.getProduct_id()))
                .collect(Collectors.toList());

        model.addAttribute("productDetail", product);
        model.addAttribute("products", relatedProducts);

        return "cart/cart-detail";
    }

    @GetMapping("/cart-list")
    public String home(@RequestParam(defaultValue = "0") int pageNo,
                       @RequestParam(defaultValue = "5") int pageSize,
                       @RequestParam(defaultValue = "createdAt") String orderBy,
                       @RequestParam(defaultValue = "true") boolean isDesc,
                       Model model,
                       HttpSession session,
                       @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return "redirect:/authority/signin";
        int userId = currentUser.getUserId();

        orderBy = PageParams.sortField(orderBy, Set.of("createdAt", "quantity"), "createdAt");
        Pageable pageable = PageParams.of(pageNo, pageSize, orderBy, isDesc);

        Page<CartItem> cartItems = cartItemService.getCartByUserPaging(userId, pageable);

        List<CartItem> allCartItems = cartItemService.getCartByUser(userId);
        BigDecimal subtotal = pricingService.sumSubtotal(allCartItems);
        int totalWeight = shippingFeeCalculator.calculateTotalWeightGrams(allCartItems);
        String defaultProvince = resolveDefaultProvinceCode(userId);
        BigDecimal rawShipping = shippingFeeCalculator.calculateFee(defaultProvince, totalWeight, subtotal);

        String appliedVoucherCode = (String) session.getAttribute(SESSION_VOUCHER_KEY);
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
                session.removeAttribute(SESSION_VOUCHER_KEY);
                model.addAttribute("voucherWarning", ex.getMessage());
                appliedVoucherCode = null;
            }
        }
        PriceBreakdown breakdown = pricingService.calculate(subtotal, discount, effectiveShipping);

        List<Product> products = productService.findBestSeller(5);

        model.addAttribute("cartItems", cartItems);
        model.addAttribute("currentPage", pageNo);
        model.addAttribute("totalPages", cartItems.getTotalPages());
        model.addAttribute("orderBy", orderBy);
        model.addAttribute("isDesc", isDesc);
        model.addAttribute("appliedVoucherCode", appliedVoucherCode);

        model.addAttribute("originalPrice", breakdown.getSubtotal());
        model.addAttribute("savings", breakdown.getDiscount());
        model.addAttribute("storePickup", breakdown.getShippingFee());
        model.addAttribute("tax", breakdown.getTax());
        model.addAttribute("total", breakdown.getGrandTotal());

        model.addAttribute("products", products);

        return "cart/cart-list";
    }

    @PostMapping("/voucher")
    public String applyVoucher(@RequestParam(required = false) String voucherCode,
                               @RequestParam(required = false) String action,
                               @RequestParam(defaultValue = "/cart/cart-list") String redirectTo,
                               HttpSession session,
                               RedirectAttributes redirectAttributes,
                               @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return "redirect:/authority/signin";
        String safeRedirect = "/checkout".equals(redirectTo) ? "/checkout" : "/cart/cart-list";

        if ("clear".equalsIgnoreCase(action) || voucherCode == null || voucherCode.isBlank()) {
            session.removeAttribute(SESSION_VOUCHER_KEY);
            redirectAttributes.addFlashAttribute("voucherSuccess", "Đã bỏ áp dụng mã giảm giá");
            return "redirect:" + safeRedirect;
        }

        int userId = currentUser.getUserId();
        List<CartItem> cartItems = cartItemService.getCartByUser(userId);
        BigDecimal subtotal = pricingService.sumSubtotal(cartItems);
        int totalWeight = shippingFeeCalculator.calculateTotalWeightGrams(cartItems);
        BigDecimal rawShipping = shippingFeeCalculator.calculateFee(resolveDefaultProvinceCode(userId), totalWeight, subtotal);

        try {
            VoucherService.VoucherApplication app = voucherService.preview(voucherCode, userId, subtotal, rawShipping);
            session.setAttribute(SESSION_VOUCHER_KEY, app.code());
            redirectAttributes.addFlashAttribute("voucherSuccess", "Đã áp dụng mã giảm giá " + app.code());
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("voucherError", ex.getMessage());
        }
        return "redirect:" + safeRedirect;
    }

    @PostMapping("/add")
    public String addToCart(@RequestParam Integer productId,
                            @RequestParam(defaultValue = "1") Integer quantity,
                            @AuthenticationPrincipal CustomUserDetails currentUser) {
        try {
            if (currentUser == null) return "redirect:/authority/signin";
            int userId = currentUser.getUserId();
            cartItemService.addToCart(userId, productId, quantity);
        } catch (Exception e) {
            return "redirect:/cart/cart-list?result=fail";
        }
        return "redirect:/cart/cart-list?result=success";
    }

    @PostMapping("/update")
    public String updateCartItem(@RequestParam Integer cartItemId,
                                 @RequestParam Integer quantity,
                                 @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return "redirect:/authority/signin";
        try {
            cartItemService.updateCartItem(currentUser.getUserId(), cartItemId, quantity);
        } catch (Exception e) {
            return "redirect:/cart/cart-list?result=fail";
        }
        return "redirect:/cart/cart-list?result=success";
    }

    @PostMapping("/delete")
    public String deleteCartItem(@RequestParam Integer cartItemId,
                                 @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return "redirect:/authority/signin";
        try {
            cartItemService.deleteCartItem(currentUser.getUserId(), cartItemId);
        } catch (Exception e) {
            return "redirect:/cart/cart-list?result=fail";
        }
        return "redirect:/cart/cart-list?result=success";
    }

    @GetMapping("/count")
    @ResponseBody
    public int getCartCount(@AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return 0;
        return cartItemService.getCartItemCount(currentUser.getUserId());
    }

    private String resolveDefaultProvinceCode(int userId) {
        List<UserAddress> addresses = userAddressService.getAddressesForUser(userId);
        return addresses.stream()
                .filter(UserAddress::isDefault)
                .findFirst()
                .or(() -> addresses.stream().findFirst())
                .map(addr -> addr.getWard() != null && addr.getWard().getProvinces() != null
                        ? addr.getWard().getProvinces().getProvince_code() : null)
                .orElse(null);
    }
}
