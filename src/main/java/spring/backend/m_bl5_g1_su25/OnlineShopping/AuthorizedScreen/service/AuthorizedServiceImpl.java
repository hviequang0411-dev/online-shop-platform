package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.service;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.ForgotPasswordRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.ResetPasswordRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.SignUpRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.entity.EmailVerificationToken;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.entity.PasswordResetToken;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.mapper.AuthorizedMapper;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.repository.EmailVerificationTokenRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.repository.PasswordResetTokenRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.CustomerRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthorizedServiceImpl implements AuthorizedService {
    CustomerRepository customerRepository;
    AuthorizedMapper authorizedMapper;
    UserRepository userRepository;
    PasswordEncoder passwordEncoder;
    EmailService emailService;
    PasswordResetTokenRepository passwordResetTokenRepository;
    EmailVerificationTokenRepository emailVerificationTokenRepository;
    CacheEvictor cacheEvictor;

    @Override
    @Transactional
    public Customer signUp(SignUpRequest request) {
        if (request.getEmail() != null && userRepository.findByEmail(request.getEmail().trim()).isPresent()) {
            throw new BusinessException("Email đã được sử dụng cho tài khoản khác");
        }
        User user = authorizedMapper.toUser(request);
        user.setEmail(request.getEmail().trim());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setCreatedAt(LocalDateTime.now());
        user.setStatus(UserStatus.PENDING_VERIFICATION);
        User savedUser = userRepository.save(user);

        Customer customer = authorizedMapper.toCustomer(request);
        customer.setUser(savedUser);
        Customer savedCustomer = customerRepository.save(customer);

        issueAndSendVerificationEmail(savedUser);
        return savedCustomer;
    }

    @Override
    @Transactional
    public boolean verifyEmailToken(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        Optional<EmailVerificationToken> tokenOpt = emailVerificationTokenRepository.findByToken(token.trim());
        if (tokenOpt.isEmpty()) {
            return false;
        }
        EmailVerificationToken verifToken = tokenOpt.get();
        if (verifToken.isUsed() || verifToken.getExpiryDate().isBefore(LocalDateTime.now())) {
            return false;
        }
        User user = verifToken.getUser();
        verifToken.setUsed(true);
        emailVerificationTokenRepository.save(verifToken);
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            user.setStatus(UserStatus.ACTIVE);
            userRepository.save(user);
            cacheEvictor.userStatusChanged(user.getUser_id());
        }
        return true;
    }

    @Override
    @Transactional
    public void resendVerificationEmail(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        User user = findUserByEmail(email.trim());
        if (user == null || Boolean.TRUE.equals(user.getIsDeleted())
                || user.getStatus() != UserStatus.PENDING_VERIFICATION) {
            return;
        }
        emailVerificationTokenRepository.deleteByUser(user);
        issueAndSendVerificationEmail(user);
    }

    private void issueAndSendVerificationEmail(User user) {
        String token = UUID.randomUUID().toString();
        emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                .token(token)
                .user(user)
                .expiryDate(LocalDateTime.now().plusHours(24))
                .createdAt(LocalDateTime.now())
                .used(false)
                .build());
        try {
            emailService.sendVerificationEmail(user, token);
        } catch (Exception ex) {
            log.warn("Failed to queue verification email for user {}", user.getUsername(), ex);
        }
    }

    @Override
    public User login(String username, String password) {
        User user = findUserByUsername(username);
        if (user != null && passwordEncoder.matches(password, user.getPassword())) {
            return user;
        }
        return null;
    }

    @Override
    public User findUserByEmail(String email) {
        return userRepository.findByEmail(email).orElse(null);
    }

    @Override
    @Transactional
    public void sendPasswordResetToken(ForgotPasswordRequest request) {
        User user = findUserByEmail(request.getEmail());
        if (user == null || Boolean.TRUE.equals(user.getIsDeleted()) || user.getStatus() != UserStatus.ACTIVE) {
            log.debug("Password reset requested for non-existent or inactive email");
            return;
        }
        passwordResetTokenRepository.deleteByUser(user);
        String token = UUID.randomUUID().toString();
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .token(token)
                .user(user)
                .expiryDate(LocalDateTime.now().plusMinutes(15))
                .createdAt(LocalDateTime.now())
                .used(false)
                .build();
        passwordResetTokenRepository.save(resetToken);
        try {
            emailService.sendPasswordResetEmail(user, token);
        } catch (Exception ex) {
            log.warn("Failed to send password reset email for user {}", user.getUsername(), ex);
        }
    }

    @Override
    public boolean isValidToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            return false;
        }
        Optional<PasswordResetToken> resetTokenOpt = passwordResetTokenRepository.findByToken(token);
        if (resetTokenOpt.isEmpty()) {
            return false;
        }
        PasswordResetToken resetToken = resetTokenOpt.get();
        return !resetToken.isUsed() && resetToken.getExpiryDate().isAfter(LocalDateTime.now());
    }

    @Override
    @Transactional
    public boolean resetPassword(ResetPasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            return false;
        }
        Optional<PasswordResetToken> resetTokenOpt = passwordResetTokenRepository.findByToken(request.getToken());
        if (resetTokenOpt.isEmpty()) {
            return false;
        }
        PasswordResetToken resetToken = resetTokenOpt.get();
        if (resetToken.isUsed() || resetToken.getExpiryDate().isBefore(LocalDateTime.now())) {
            return false;
        }
        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        resetToken.setUsed(true);
        passwordResetTokenRepository.save(resetToken);
        return true;
    }

    @Override
    public User findUserByUsername(String username) {
        return userRepository.findByUsername(username).orElse(null);
    }
}
