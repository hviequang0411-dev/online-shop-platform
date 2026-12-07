package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.review.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.entity.ProductReview;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service.ProductReviewService;

@Controller
@RequestMapping("/admin/reviews")
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
@RequiredArgsConstructor
public class ReviewModerationController {

    private final ProductReviewService reviewService;

    @GetMapping
    public String listReviews(
            @RequestParam(required = false) Boolean hidden,
            @RequestParam(required = false) Integer star,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Model model) {
        Page<ProductReview> reviews = reviewService.getReviewsForModeration(hidden, star, keyword, page, size);
        model.addAttribute("reviews", reviews);
        model.addAttribute("hiddenFilter", hidden);
        model.addAttribute("starFilter", star);
        model.addAttribute("keyword", keyword);
        return "admin/reviews";
    }

    @PostMapping("/{id}/toggle-hidden")
    public String toggleHidden(
            @PathVariable Integer id,
            @RequestParam boolean hidden,
            RedirectAttributes redirectAttributes) {
        reviewService.setHidden(id, hidden);
        redirectAttributes.addFlashAttribute("success", hidden ? "Đã ẩn đánh giá #" + id : "Đã hiện lại đánh giá #" + id);
        return "redirect:/admin/reviews";
    }
}
