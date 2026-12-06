package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.controller;


import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.GuestCartService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.dto.PriceBreakdown;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.PricingService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;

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
    private final GuestCartService guestCartService;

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



    /** Signed-in users see their saved cart; visitors see the session cart (merged into theirs on sign-in). */
    @GetMapping("/cart-list")
    public String home(@RequestParam(defaultValue = "0") int pageNo,
                       @RequestParam(defaultValue = "5") int pageSize,
                       @RequestParam(defaultValue = "createdAt") String orderBy,
                       @RequestParam(defaultValue = "true") boolean isDesc,
                       Model model,
                       HttpSession session,
                       @AuthenticationPrincipal CustomUserDetails currentUser) {

        orderBy = PageParams.sortField(orderBy, Set.of("createdAt", "quantity"), "createdAt");
        Pageable pageable = PageParams.of(pageNo, pageSize, orderBy, isDesc);

        Page<CartItem> cartItems;
        BigDecimal subtotal;
        if (currentUser == null) {
            List<CartItem> all = guestCartService.view(session);
            int from = (int) Math.min(pageable.getOffset(), all.size());
            int to = Math.min(from + pageable.getPageSize(), all.size());
            cartItems = new PageImpl<>(all.subList(from, to), pageable, all.size());
            subtotal = guestCartService.total(all);
        } else {
            cartItems = cartItemService.getCartByUserPaging(currentUser.getUserId(), pageable);
            subtotal = cartItemService.getCartTotalPrice(currentUser.getUserId());
        }

        PriceBreakdown breakdown = pricingService.calculate(subtotal);
        List<Product> products = productService.findBestSeller(5);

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

    @PostMapping("/add")
    public String addToCart(@RequestParam Integer productId,
                            @RequestParam(defaultValue = "1") Integer quantity,
                            HttpSession session,
                            @AuthenticationPrincipal CustomUserDetails currentUser) {
        try {
            if (currentUser == null) {
                guestCartService.add(session, productId, quantity);
            } else {
                cartItemService.addToCart(currentUser.getUserId(), productId, quantity);
            }
        } catch (Exception e) {
            return "redirect:/cart/cart-list?result=fail";
        }
        return "redirect:/cart/cart-list?result=success";
    }

    /** For visitors cartItemId is the product id (see GuestCartService#view). */
    @PostMapping("/update")
    public String updateCartItem(@RequestParam Integer cartItemId,
                                 @RequestParam Integer quantity,
                                 HttpSession session,
                                 @AuthenticationPrincipal CustomUserDetails currentUser) {
        try {
            if (currentUser == null) {
                guestCartService.update(session, cartItemId, quantity);
            } else {
                cartItemService.updateCartItem(currentUser.getUserId(), cartItemId, quantity);
            }
        } catch (Exception e) {
            return "redirect:/cart/cart-list?result=fail";
        }
        return "redirect:/cart/cart-list?result=success";
    }

    /** For visitors cartItemId is the product id (see GuestCartService#view). */
    @PostMapping("/delete")
    public String deleteCartItem(@RequestParam Integer cartItemId,
                                 HttpSession session,
                                 @AuthenticationPrincipal CustomUserDetails currentUser) {
        try {
            if (currentUser == null) {
                guestCartService.remove(session, cartItemId);
            } else {
                cartItemService.deleteCartItem(currentUser.getUserId(), cartItemId);
            }
        } catch (Exception e) {
            return "redirect:/cart/cart-list?result=fail";
        }
        return "redirect:/cart/cart-list?result=success";
    }

    @GetMapping("/count")
    @ResponseBody
    public int getCartCount(HttpSession session, @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) return guestCartService.count(session);
        return cartItemService.getCartItemCount(currentUser.getUserId());
    }

}
