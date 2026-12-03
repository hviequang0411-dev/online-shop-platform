package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.controller;

import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.ForgotPasswordRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.ResetPasswordRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.SignInRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.SignUpRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.service.AuthorizedService;

@Controller
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AuthorizedController {

    private final AuthorizedService authorizedService;

    @Autowired
    public AuthorizedController(AuthorizedService authorizedService) {
        this.authorizedService = authorizedService;
    }

    @GetMapping("/authority/signup")
    public String showSignUp(Model model) {
        model.addAttribute("SignUprequest", new SignUpRequest());
        return "/authority/signup";
    }

    @GetMapping("/authority/signin")
    public String showLogin(@RequestParam(value = "error", required = false) String error,
                            @RequestParam(value = "locked", required = false) String locked,
                            @RequestParam(value = "disabled", required = false) String disabled,
                            @RequestParam(value = "expired", required = false) String expired,
                            Model model) {
        model.addAttribute("SignInRequest", new SignInRequest());
        if (locked != null) {
            model.addAttribute("error", "Tài khoản tạm thời bị khóa do đăng nhập sai nhiều lần. Vui lòng thử lại sau.");
        } else if (disabled != null) {
            model.addAttribute("error", "Tài khoản không được phép hoạt động hoặc đã bị khóa.");
        } else if (expired != null) {
            model.addAttribute("error", "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
        } else if (error != null) {
            model.addAttribute("error", "Tài khoản hoặc mật khẩu không đúng");
        }
        return "/authority/signin";
    }

    @GetMapping("/authority/forgot-password")
    public String showForgotPasswordForm(Model model) {
        model.addAttribute("forgotPasswordRequest", new ForgotPasswordRequest());
        return "/authority/forgot-password";
    }

    @PostMapping("/authority/forgot-password")
    public String processForgotPassword(@Valid @ModelAttribute("forgotPasswordRequest") ForgotPasswordRequest request,
        BindingResult bindingResult,
        Model model,
        RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "/authority/forgot-password";
        }

        try {
            authorizedService.sendPasswordResetToken(request);
            redirectAttributes.addFlashAttribute("successMessage",
                "Đã gửi liên kết đặt lại mật khẩu đến email của bạn. Vui lòng kiểm tra email và làm theo hướng dẫn.");
            return "redirect:/authority/signin";
        } catch (Exception e) {
            model.addAttribute("error", e.getMessage());
            return "/authority/forgot-password";
        }
    }
    @GetMapping("/authority/reset-password")
    public String showResetPasswordForm(@RequestParam("token") String token, Model model) {
        if (!authorizedService.isValidToken(token)) {
            model.addAttribute("error", "Liên kết đặt lại mật khẩu không hợp lệ hoặc đã hết hạn");
            return "/authority/signin";
        }
        ResetPasswordRequest resetRequest = new ResetPasswordRequest();
        resetRequest.setToken(token);
        model.addAttribute("resetPasswordRequest", resetRequest);
        return "/authority/reset-password";
    }

    @PostMapping("/authority/reset-password")
    public String processResetPassword(@Valid @ModelAttribute("resetPasswordRequest") ResetPasswordRequest request,
                                      BindingResult bindingResult,
                                      Model model,
                                      RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "/authority/reset-password";
        }
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            model.addAttribute("error", "Mật khẩu mới và xác nhận mật khẩu không khớp");
            return "/authority/reset-password";
        }

        try {
            boolean success = authorizedService.resetPassword(request);
            if (success) {
                SecurityContextHolder.clearContext();
                redirectAttributes.addFlashAttribute("successMessage",
                    "Đặt lại mật khẩu thành công! Vui lòng đăng nhập với mật khẩu mới.");
                return "redirect:/authority/signin";
            } else {
                model.addAttribute("error", "Liên kết đặt lại mật kh��u không hợp lệ hoặc đã hết hạn");
                return "/authority/reset-password";
            }
        } catch (Exception e) {
            model.addAttribute("error", "Đã xảy ra lỗi khi đặt lại mật khẩu: " + e.getMessage());
            return "/authority/reset-password";
        }
    }

    @PostMapping("/authority/signup")
    public String signUp(@ModelAttribute SignUpRequest SignUprequest, Model model) {
        try{
            if (SignUprequest.getUsername() == null || SignUprequest.getUsername().trim().isEmpty()) {
                model.addAttribute("error", "Tên đăng nhập không được để trống");
                model.addAttribute("SignUprequest", SignUprequest);
                return "authority/signup";
            }

            if (SignUprequest.getPassword() == null || SignUprequest.getPassword().length() < 6) {
                model.addAttribute("error", "Mật khẩu phải có ít nhất 6 ký tự");
                model.addAttribute("SignUprequest", SignUprequest);
                return "authority/signup";
            }

            if (SignUprequest.getEmail() == null || !SignUprequest.getEmail().contains("@")) {
                model.addAttribute("error", "Email không hợp lệ");
                model.addAttribute("SignUprequest", SignUprequest);
                return "authority/signup";
            }

            SignUprequest.setUsername(SignUprequest.getUsername().trim());//xóa khoảng trắng

            if (authorizedService.findUserByUsername(SignUprequest.getUsername()) != null) {
                model.addAttribute("error", "Tên đăng nhập đã tồn tại. Vui lòng chọn tên đăng nhập khác.");
                model.addAttribute("SignUprequest", SignUprequest);
                return "authority/signup";
            }

            authorizedService.signUp(SignUprequest);
            return "redirect:/authority/signin?success";
        } catch (Exception e) {
            model.addAttribute("error", "Đăng ký không thành công: " + e.getMessage());
            model.addAttribute("SignUprequest", SignUprequest);
            return "authority/signup";
        }
    }
}
