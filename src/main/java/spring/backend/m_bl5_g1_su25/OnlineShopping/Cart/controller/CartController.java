package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.controller;


import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.PricingService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.shipping.ShippingFeeCalculator;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.UserAddressService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;

import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

import java.math.BigDecimal;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartItemService cartItemService;
    private final ProductService productService;
    private final PricingService pricingService;
    private final ShippingFeeCalculator shippingFeeCalculator;
    private final UserAddressService userAddressService;

    @GetMapping("/product/{productId}")
    public String productDetail(@PathVariable Integer productId, Model model) {
        // Lấy sản phẩm chi tiết
        Product product = productService.findById(productId).orElse(null);

        if (product == null) {
            // Nếu không tìm thấy -> trả về trang lỗi 404
            return "error/404";
        }

        // Lấy danh sách categoryId của sản phẩm
        List<Integer> categoryIds = product.getCategories().stream()
                .map(Category::getCategory_id)
                .collect(Collectors.toList());

        // Phân trang: lấy 5 sản phẩm liên quan
        Pageable pageable = PageRequest.of(0, 5);

        List<Product> relatedProducts = categoryIds.isEmpty() ? List.of() : productService
                .findByCategoryIds(categoryIds, pageable)
                .getContent()
                .stream()
                .filter(p -> !p.getProduct_id().equals(product.getProduct_id())) // bỏ chính nó
                .collect(Collectors.toList());

        // Đẩy dữ liệu ra view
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
                       @AuthenticationPrincipal CustomUserDetails currentUser) {

        if (currentUser == null) return "redirect:/authority/signin";
        int userId = currentUser.getUserId();

        orderBy = PageParams.sortField(orderBy, Set.of("createdAt", "quantity"), "createdAt");
        Pageable pageable = PageParams.of(pageNo, pageSize, orderBy, isDesc);

        // Lấy giỏ hàng theo user có phân trang
        Page<CartItem> cartItems = cartItemService.getCartByUserPaging(userId, pageable);

        // Tính toán giá trị giỏ hàng qua PricingService + ShippingFeeCalculator
        List<CartItem> allCartItems = cartItemService.getCartByUser(userId);
        BigDecimal subtotal = pricingService.sumSubtotal(allCartItems);
        int totalWeight = shippingFeeCalculator.calculateTotalWeightGrams(allCartItems);
        String defaultProvince = resolveDefaultProvinceCode(userId);
        BigDecimal shippingFee = shippingFeeCalculator.calculateFee(defaultProvince, totalWeight, subtotal);
        PriceBreakdown breakdown = pricingService.calculate(subtotal, BigDecimal.ZERO, shippingFee);

        // Lấy danh sách sản phẩm bán chạy
        List<Product> products = productService.findBestSeller(5);

        // --- Đẩy dữ liệu ra view ---
        model.addAttribute("cartItems", cartItems);
        model.addAttribute("currentPage", pageNo);
        model.addAttribute("totalPages", cartItems.getTotalPages());
        model.addAttribute("orderBy", orderBy);
        model.addAttribute("isDesc", isDesc);

        model.addAttribute("originalPrice", breakdown.getSubtotal());
        model.addAttribute("savings", breakdown.getDiscount());
        model.addAttribute("storePickup", breakdown.getShippingFee());
        model.addAttribute("tax", breakdown.getTax());
        model.addAttribute("total", breakdown.getGrandTotal());

        model.addAttribute("products", products);

        return "cart/cart-list";
    }



    // Thêm vào giỏ hàng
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

    // Update cart item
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

    // Delete cart item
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
