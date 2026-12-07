package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.service;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.OrderPlacedEvent;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.OrderStatusChangedEvent;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.event.PaymentSucceededEvent;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final SpringTemplateEngine templateEngine;
    private final String baseUrl;
    private final String fromAddress;

    public EmailService(JavaMailSender mailSender,
                        SpringTemplateEngine templateEngine,
                        @Value("${app.base-url:http://localhost:8080}") String baseUrl,
                        @Value("${app.mail.from:no-reply@smartshop.local}") String fromAddress) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.fromAddress = fromAddress;
    }

    public String buildPasswordResetLink(String token) {
        return baseUrl + "/authority/reset-password?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    public String buildEmailVerificationLink(String token) {
        return baseUrl + "/authority/verify-email?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    @Async("mailTaskExecutor")
    public CompletableFuture<Void> sendPasswordResetEmail(User user, String token) {
        sendHtml(
                user.getEmail(),
                "Đặt lại mật khẩu - AuraShop",
                "mail/password-reset",
                Map.of("username", user.getUsername(), "resetLink", buildPasswordResetLink(token)));
        return CompletableFuture.completedFuture(null);
    }

    @Async("mailTaskExecutor")
    public CompletableFuture<Void> sendVerificationEmail(User user, String token) {
        sendHtml(
                user.getEmail(),
                "Xác thực tài khoản - AuraShop",
                "mail/verify-email",
                Map.of("username", user.getUsername(), "verifyLink", buildEmailVerificationLink(token)));
        return CompletableFuture.completedFuture(null);
    }

    @Async("mailTaskExecutor")
    public CompletableFuture<Void> sendOrderPlacedEmail(OrderPlacedEvent event) {
        if (event == null || event.recipientEmail() == null || event.recipientEmail().isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        sendHtml(
                event.recipientEmail(),
                "Xác nhận đơn hàng #" + event.orderId() + " - AuraShop",
                "mail/order-placed",
                Map.of("event", event));
        return CompletableFuture.completedFuture(null);
    }

    @Async("mailTaskExecutor")
    public CompletableFuture<Void> sendOrderStatusChangedEmail(OrderStatusChangedEvent event) {
        if (event == null || event.recipientEmail() == null || event.recipientEmail().isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        sendHtml(
                event.recipientEmail(),
                "Cập nhật đơn hàng #" + event.orderId() + " - AuraShop",
                "mail/order-status-changed",
                Map.of("event", event));
        return CompletableFuture.completedFuture(null);
    }

    @Async("mailTaskExecutor")
    public CompletableFuture<Void> sendPaymentSucceededEmail(PaymentSucceededEvent event) {
        if (event == null || event.recipientEmail() == null || event.recipientEmail().isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        sendHtml(
                event.recipientEmail(),
                "Thanh toán thành công đơn hàng #" + event.orderId() + " - AuraShop",
                "mail/payment-succeeded",
                Map.of("event", event));
        return CompletableFuture.completedFuture(null);
    }

    private void sendHtml(String to, String subject, String template, Map<String, Object> variables) {
        try {
            Context context = new Context(Locale.forLanguageTag("vi-VN"), variables);
            String html = templateEngine.process(template, context);

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            if (mimeMessage == null) {
                mimeMessage = new MimeMessage((Session) null);
            }
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(mimeMessage);
        } catch (Exception ex) {
            log.error("Failed to send {} email to {}: {}", template, to, ex.getMessage());
            throw new IllegalStateException("Không thể gửi email: " + template, ex);
        }
    }
}
