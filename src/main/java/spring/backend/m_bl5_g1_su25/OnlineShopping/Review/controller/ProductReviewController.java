package spring.backend.m_bl5_g1_su25.OnlineShopping.Review.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.dto.EligibleReviewItemDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.entity.ProductReview;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service.ProductReviewService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.text.VietnameseTextUtils;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class ProductReviewController {

    private final ProductReviewService reviewService;
    private final ProductService productService;

    @GetMapping({"/reviews", "/product/rating"})
    public String reviewPage(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam(required = false) Integer orderId,
            @RequestParam(required = false) Integer productId,
            @RequestParam(required = false) Integer star,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Model model) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        List<EligibleReviewItemDto> eligibleItems = reviewService.getEligibleItemsForUser(currentUser.getUserId());
        Page<ProductReview> myReviews = reviewService.getMyReviews(
                currentUser.getUserId(), star, keyword, page, size);

        model.addAttribute("eligibleItems", eligibleItems);
        model.addAttribute("myReviews", myReviews);
        model.addAttribute("selectedOrderId", orderId);
        model.addAttribute("selectedProductId", productId);
        model.addAttribute("starFilter", star);
        model.addAttribute("keyword", keyword);
        return "product/rating";
    }

    @PostMapping("/reviews")
    public String submitReview(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam Integer orderId,
            @RequestParam Integer productId,
            @RequestParam int rating,
            @RequestParam(required = false) String title,
            @RequestParam String content,
            @RequestParam(value = "image", required = false) MultipartFile image,
            @RequestParam(value = "redirectTo", defaultValue = "product") String redirectTo,
            RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        try {
            reviewService.submitReview(
                    currentUser.getUserId(), orderId, productId, rating, title, content, image);
            redirectAttributes.addFlashAttribute("success", "Cảm ơn bạn! Đánh giá của bạn đã được ghi nhận.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }

        if ("reviews".equals(redirectTo)) {
            return "redirect:/reviews";
        }
        Product product = productService.findById(productId).orElse(null);
        if (product != null) {
            String slug = (product.getSlug() != null && !product.getSlug().isBlank())
                    ? product.getSlug()
                    : VietnameseTextUtils.toSlug(product.getName());
            return "redirect:/p/" + slug + "-" + productId + "#reviews";
        }
        return "redirect:/reviews";
    }
}
