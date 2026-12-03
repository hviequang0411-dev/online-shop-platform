package spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.dto.ProfileViewDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.dto.request.ProfileEditRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service.ProfileService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;

@Controller
@RequestMapping("/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping("/view")
    public String viewProfile(Model model,
                              @AuthenticationPrincipal CustomUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        User user = profileService.getUserById(currentUser.getUserId());

        try {
            ProfileViewDto profile = profileService.getProfileView(user);
            model.addAttribute("profile", profile);
            model.addAttribute("loggedInUser", user);
            return "profile/ViewProfile";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Không thể tải thông tin hồ sơ");
            return redirectToHome(user);
        }
    }

    @GetMapping("/edit")
    public String editProfile(Model model,
                              @AuthenticationPrincipal CustomUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        User user = profileService.getUserById(currentUser.getUserId());

        try {
            ProfileViewDto profile = profileService.getProfileView(user);

            ProfileEditRequest editRequest = ProfileEditRequest.builder()
                .username(user.getUsername())
                .email(user.getEmail())
                .phoneNumber(user.getPhoneNumber())
                .address1(user.getAddress1())
                .address2(user.getAddress2())
                .firstname(profile.getFirstName())
                .lastname(profile.getLastName())
                .build();

            model.addAttribute("profileEditRequest", editRequest);
            model.addAttribute("loggedInUser", user);
            return "profile/EditProfile";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Không thể tải thông tin hồ sơ");
            return "redirect:/profile/view";
        }
    }

    @PostMapping("/edit")
    public String updateProfile(@Valid @ModelAttribute("profileEditRequest") ProfileEditRequest request,
                               BindingResult bindingResult,
                               @AuthenticationPrincipal CustomUserDetails currentUser,
                               Model model,
                               RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        User user = profileService.getUserById(currentUser.getUserId());

        if (bindingResult.hasErrors()) {
            model.addAttribute("loggedInUser", user);
            return "profile/EditProfile";
        }

        try {
            User updatedUser = profileService.updateProfile(user, request);
            CustomUserDetails refreshed = CustomUserDetails.from(updatedUser);
            Authentication currentAuth = SecurityContextHolder.getContext().getAuthentication();
            UsernamePasswordAuthenticationToken newAuth = new UsernamePasswordAuthenticationToken(
                    refreshed,
                    currentAuth != null ? currentAuth.getCredentials() : null,
                    refreshed.getAuthorities()
            );
            SecurityContextHolder.getContext().setAuthentication(newAuth);

            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật hồ sơ thành công!");
            return "redirect:/profile/view";
        } catch (Exception e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("loggedInUser", user);
            return "profile/EditProfile";
        }
    }

    private String redirectToHome(User user) {
        if (user.getRole() == Role.ADMIN) return "redirect:/account-list";
        return user.getRole() == Role.STAFF ? "redirect:/staff/staff-dashboard" : "redirect:/guest";
    }
}
