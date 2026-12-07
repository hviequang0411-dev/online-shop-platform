package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.voucher.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.voucher.service.VoucherAdminService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Voucher;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.VoucherType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/admin/vouchers")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class VoucherAdminController {

    private final VoucherAdminService voucherAdminService;

    @GetMapping
    public String listVouchers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Integer editId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Model model) {
        Page<Voucher> vouchers = voucherAdminService.search(keyword, active, page, size);
        Voucher editing = editId != null ? voucherAdminService.getById(editId) : new Voucher();
        model.addAttribute("vouchers", vouchers);
        model.addAttribute("editing", editing);
        model.addAttribute("keyword", keyword);
        model.addAttribute("activeFilter", active);
        model.addAttribute("voucherTypes", VoucherType.values());
        return "admin/vouchers";
    }

    @PostMapping("/save")
    public String saveVoucher(
            @RequestParam(required = false) Integer voucherId,
            @RequestParam String code,
            @RequestParam VoucherType type,
            @RequestParam BigDecimal value,
            @RequestParam(required = false) BigDecimal maxDiscount,
            @RequestParam(required = false) BigDecimal minOrderAmount,
            @RequestParam(required = false) Integer usageLimit,
            @RequestParam(required = false) Integer perUserLimit,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startsAt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime expiresAt,
            @RequestParam(defaultValue = "true") boolean active,
            RedirectAttributes redirectAttributes) {
        try {
            Voucher saved = voucherAdminService.saveVoucher(
                    voucherId, code, type, value, maxDiscount, minOrderAmount,
                    usageLimit, perUserLimit, startsAt, expiresAt, active);
            redirectAttributes.addFlashAttribute("success", "Đã lưu mã giảm giá " + saved.getCode());
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/admin/vouchers";
    }

    @PostMapping("/{id}/toggle")
    public String toggleVoucher(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        Voucher updated = voucherAdminService.toggleActive(id);
        redirectAttributes.addFlashAttribute(
                "success",
                "Đã chuyển trạng thái voucher " + updated.getCode() + " thành "
                        + (Boolean.TRUE.equals(updated.getActive()) ? "Hoạt động" : "Tạm khóa"));
        return "redirect:/admin/vouchers";
    }
}
