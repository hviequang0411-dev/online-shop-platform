package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.service;

import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.ForgotPasswordRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.ResetPasswordRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.SignUpRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

public interface AuthorizedService {
    Customer signUp(SignUpRequest request);
    User login(String username, String password);
    User findUserByUsername(String username);
    User findUserByEmail(String email);
    void sendPasswordResetToken(ForgotPasswordRequest request);
    boolean resetPassword(ResetPasswordRequest request);
    boolean isValidToken(String token);
    boolean verifyEmailToken(String token);
    void resendVerificationEmail(String email);
}
