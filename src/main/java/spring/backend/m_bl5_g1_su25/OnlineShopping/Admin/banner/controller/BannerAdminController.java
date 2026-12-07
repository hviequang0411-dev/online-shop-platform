package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.entity.Banner;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.service.BannerService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

@Controller
@RequestMapping("/admin/banners")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class BannerAdminController {

    private final BannerService bannerService;

    @GetMapping
    public String listBanners(@RequestParam(required = false) Integer editId, Model model) {
        model.addAttribute("banners", bannerService.getAllBanners());
        model.addAttribute("editing", editId != null ? bannerService.getById(editId) : new Banner());
        return "admin/banners";
    }

    @PostMapping("/save")
    public String saveBanner(
            @RequestParam(required = false) Integer bannerId,
            @RequestParam String title,
            @RequestParam(required = false) String subtitle,
            @RequestParam(required = false) String imageUrl,
            @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
            @RequestParam(required = false) String linkUrl,
            @RequestParam(defaultValue = "HOME_HERO") String position,
            @RequestParam(defaultValue = "0") Integer sortOrder,
            @RequestParam(defaultValue = "true") boolean active,
            RedirectAttributes redirectAttributes) {
        try {
            Banner saved = bannerService.saveBanner(
                    bannerId, title, subtitle, imageUrl, imageFile, linkUrl, position, sortOrder, active);
            redirectAttributes.addFlashAttribute("success", "Đã lưu banner: " + saved.getTitle());
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/admin/banners";
    }

    @PostMapping("/{id}/toggle")
    public String toggleBanner(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        Banner saved = bannerService.toggleActive(id);
        redirectAttributes.addFlashAttribute(
                "success",
                "Banner \"" + saved.getTitle() + "\" đã " + (Boolean.TRUE.equals(saved.getActive()) ? "hiển thị" : "tạm ẩn"));
        return "redirect:/admin/banners";
    }

    @PostMapping("/{id}/delete")
    public String deleteBanner(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        bannerService.deleteBanner(id);
        redirectAttributes.addFlashAttribute("success", "Đã xóa banner #" + id);
        return "redirect:/admin/banners";
    }
}
