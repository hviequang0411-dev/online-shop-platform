package spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.dto.request.UserAddressRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.UserAddressService;

@Controller
@RequestMapping("/profile/addresses")
@RequiredArgsConstructor
public class UserAddressController {

    private final UserAddressService userAddressService;

    @GetMapping
    public String listAddresses(@AuthenticationPrincipal CustomUserDetails currentUser, Model model) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        model.addAttribute("addresses", userAddressService.getAddressesForUser(currentUser.getUserId()));
        if (!model.containsAttribute("addressRequest")) {
            model.addAttribute("addressRequest", new UserAddressRequest());
        }
        return "profile/addresses";
    }

    @PostMapping
    public String createAddress(@Valid @ModelAttribute("addressRequest") UserAddressRequest request,
                                BindingResult bindingResult,
                                @AuthenticationPrincipal CustomUserDetails currentUser,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        if (bindingResult.hasErrors()) {
            model.addAttribute("addresses", userAddressService.getAddressesForUser(currentUser.getUserId()));
            model.addAttribute("error", bindingResult.getAllErrors().get(0).getDefaultMessage());
            return "profile/addresses";
        }
        userAddressService.createAddress(currentUser.getUserId(), request);
        redirectAttributes.addFlashAttribute("success", "Đã thêm địa chỉ nhận hàng mới!");
        return "redirect:/profile/addresses";
    }

    @PostMapping("/{id}/edit")
    public String updateAddress(@PathVariable Integer id,
                                @Valid @ModelAttribute("addressRequest") UserAddressRequest request,
                                BindingResult bindingResult,
                                @AuthenticationPrincipal CustomUserDetails currentUser,
                                RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("error", bindingResult.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/profile/addresses";
        }
        userAddressService.updateAddress(currentUser.getUserId(), id, request);
        redirectAttributes.addFlashAttribute("success", "Đã cập nhật địa chỉ!");
        return "redirect:/profile/addresses";
    }

    @PostMapping("/{id}/default")
    public String setDefaultAddress(@PathVariable Integer id,
                                    @AuthenticationPrincipal CustomUserDetails currentUser,
                                    RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        userAddressService.setDefault(currentUser.getUserId(), id);
        redirectAttributes.addFlashAttribute("success", "Đã đặt làm địa chỉ mặc định!");
        return "redirect:/profile/addresses";
    }

    @PostMapping("/{id}/delete")
    public String deleteAddress(@PathVariable Integer id,
                                @AuthenticationPrincipal CustomUserDetails currentUser,
                                RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        userAddressService.deleteAddress(currentUser.getUserId(), id);
        redirectAttributes.addFlashAttribute("success", "Đã xóa địa chỉ!");
        return "redirect:/profile/addresses";
    }
}
