package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final String baseUrl;
    private final String fromAddress;

    public EmailService(JavaMailSender mailSender,
                        @Value("${app.base-url:http://localhost:8080}") String baseUrl,
                        @Value("${app.mail.from:no-reply@smartshop.local}") String fromAddress) {
        this.mailSender = mailSender;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.fromAddress = fromAddress;
    }

    public String buildPasswordResetLink(String token) {
        return baseUrl + "/authority/reset-password?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    public void sendPasswordResetEmail(User user, String token) {
        String content = String.format(
                "Xin chào %s,%n%n"
                        + "Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn.%n%n"
                        + "Vui lòng nhấp vào liên kết dưới đây để đặt lại mật khẩu:%n"
                        + "%s%n%n"
                        + "Liên kết này sẽ hết hạn sau 15 phút.%n%n"
                        + "Nếu bạn không yêu cầu đặt lại mật khẩu, vui lòng bỏ qua email này.%n%n"
                        + "Trân trọng,%n"
                        + "Đội ngũ Smart Shop",
                user.getUsername(), buildPasswordResetLink(token));

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(user.getEmail());
        message.setFrom(fromAddress);
        message.setSubject("Đặt lại mật khẩu - Smart Shop");
        message.setText(content);
        try {
            mailSender.send(message);
        } catch (Exception e) {
            log.error("Failed to send password reset email: {}", e.getMessage());
            throw new RuntimeException("Không thể gửi email đặt lại mật khẩu", e);
        }
    }
}
