package spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.controller;


import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Cart.service.CartItemService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.CartItem;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartItemService cartItemService;
    private final ProductService productService;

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

        // Sắp xếp
        Sort sort = isDesc ? Sort.by(orderBy).descending() : Sort.by(orderBy).ascending();
        Pageable pageable = PageRequest.of(pageNo, pageSize, sort);

        // Lấy giỏ hàng theo user có phân trang
        Page<CartItem> cartItems = cartItemService.getCartByUserPaging(userId, pageable);

        // Tính toán giá trị giỏ hàng
        BigDecimal originalPrice = cartItemService.getCartTotalPrice(userId);
        BigDecimal savings = BigDecimal.ZERO; // chỗ này có thể sau này tính mã giảm giá
        BigDecimal storePickup = BigDecimal.ZERO; // phí lấy tại cửa hàng (nếu có)
        BigDecimal tax = originalPrice.multiply(new BigDecimal("0.08")); // thuế 8%

        BigDecimal total = originalPrice.subtract(savings)
                .add(storePickup)
                .add(tax);

        // Lấy danh sách sản phẩm bán chạy
        List<Product> products = productService.findBestSeller(5);

        // --- Đẩy dữ liệu ra view ---
        model.addAttribute("cartItems", cartItems);
        model.addAttribute("currentPage", pageNo);
        model.addAttribute("totalPages", cartItems.getTotalPages());
        model.addAttribute("orderBy", orderBy);
        model.addAttribute("isDesc", isDesc);

        model.addAttribute("originalPrice", originalPrice);
        model.addAttribute("savings", savings);
        model.addAttribute("storePickup", storePickup);
        model.addAttribute("tax", tax);
        model.addAttribute("total", total);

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

}