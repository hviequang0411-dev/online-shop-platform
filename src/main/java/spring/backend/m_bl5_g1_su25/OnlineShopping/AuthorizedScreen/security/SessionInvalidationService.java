package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SessionInvalidationService {

    private final SessionRegistry sessionRegistry;

    public void expireUserSessions(Integer userId) {
        if (userId == null) {
            return;
        }
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (principal instanceof CustomUserDetails details && Objects.equals(details.getUserId(), userId)) {
                for (SessionInformation sessionInfo : sessionRegistry.getAllSessions(principal, false)) {
                    sessionInfo.expireNow();
                }
            }
        }
    }
}
