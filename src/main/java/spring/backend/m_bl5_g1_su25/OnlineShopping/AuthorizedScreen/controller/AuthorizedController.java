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
                            @RequestParam(value = "rateLimited", required = false) String rateLimited,
                            @RequestParam(value = "registered", required = false) String registered,
                            @RequestParam(value = "verified", required = false) String verified,
                            @RequestParam(value = "verifyError", required = false) String verifyError,
                            Model model) {
        model.addAttribute("SignInRequest", new SignInRequest());
        if (rateLimited != null) {
            model.addAttribute("error", "Quá nhiều yêu cầu đăng nhập. Vui lòng thử lại sau ít phút.");
        } else if (locked != null) {
            model.addAttribute("error", "Tài khoản tạm thời bị khóa do đăng nhập sai nhiều lần. Vui lòng thử lại sau.");
        } else if (disabled != null) {
            model.addAttribute("error", "Tài khoản chưa xác thực email hoặc đã bị khóa.");
        } else if (expired != null) {
            model.addAttribute("error", "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
        } else if (verifyError != null) {
            model.addAttribute("error", "Liên kết xác thực email không hợp lệ hoặc đã hết hạn.");
        } else if (error != null) {
            model.addAttribute("error", "Tài khoản hoặc mật khẩu không đúng");
        }
        if (registered != null) {
            model.addAttribute("successMessage",
                    "Đăng ký thành công! Vui lòng kiểm tra email để xác thực tài khoản trước khi đăng nhập.");
        } else if (verified != null) {
            model.addAttribute("successMessage",
                    "Xác thực email thành công! Bạn có thể đăng nhập ngay bây giờ.");
        }
        return "/authority/signin";
    }

    @GetMapping("/authority/verify-email")
    public String verifyEmail(@RequestParam("token") String token) {
        if (authorizedService.verifyEmailToken(token)) {
            return "redirect:/authority/signin?verified";
        }
        return "redirect:/authority/signin?verifyError";
    }

    @PostMapping("/authority/resend-verification")
    public String resendVerification(@RequestParam("email") String email, RedirectAttributes redirectAttributes) {
        try {
            authorizedService.resendVerificationEmail(email);
        } catch (Exception ignored) {
            // Keep response neutral to prevent account enumeration
        }
        redirectAttributes.addFlashAttribute("successMessage",
                "Nếu email đang chờ xác thực, chúng tôi đã gửi lại liên kết kích hoạt tài khoản.");
        return "redirect:/authority/signin";
    }

    @GetMapping("/authority/forgot-password")
    public String showForgotPasswordForm(Model model) {
        model.addAttribute("forgotPasswordRequest", new ForgotPasswordRequest());
        return "/authority/forgot-password";
    }

    @PostMapping("/authority/forgot-password")
    public String processForgotPassword(@Valid @ModelAttribute("forgotPasswordRequest") ForgotPasswordRequest request,
        BindingResult bindingResult,
        RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "/authority/forgot-password";
        }

        try {
            authorizedService.sendPasswordResetToken(request);
        } catch (Exception ignored) {
            // Do not leak account existence via differing responses
        }
        redirectAttributes.addFlashAttribute("successMessage",
            "Nếu email tồn tại trong hệ thống, liên kết đặt lại mật khẩu đã được gửi. Vui lòng kiểm tra hộp thư của bạn.");
        return "redirect:/authority/signin";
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
                model.addAttribute("error", "Liên kết đặt lại mật khẩu không hợp lệ hoặc đã hết hạn");
                return "/authority/reset-password";
            }
        } catch (Exception e) {
            model.addAttribute("error", "Đã xảy ra lỗi khi đặt lại mật khẩu: " + e.getMessage());
            return "/authority/reset-password";
        }
    }

    @PostMapping("/authority/signup")
    public String signUp(@ModelAttribute SignUpRequest SignUprequest, Model model) {
        try {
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

            SignUprequest.setUsername(SignUprequest.getUsername().trim());

            if (authorizedService.findUserByUsername(SignUprequest.getUsername()) != null) {
                model.addAttribute("error", "Tên đăng nhập đã tồn tại. Vui lòng chọn tên đăng nhập khác.");
                model.addAttribute("SignUprequest", SignUprequest);
                return "authority/signup";
            }

            authorizedService.signUp(SignUprequest);
            return "redirect:/authority/signin?registered";
        } catch (Exception e) {
            model.addAttribute("error", "Đăng ký không thành công: " + e.getMessage());
            model.addAttribute("SignUprequest", SignUprequest);
            return "authority/signup";
        }
    }
}
