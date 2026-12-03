package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class SessionInvalidationService {

    private final SessionRegistry sessionRegistry;
    private final UserRepository userRepository;

    /**
     * Marks every session of the user as expired. With Spring Session the registry looks sessions up by
     * principal name in Redis, so sessions served by other instances are expired too; with the in-memory
     * SessionRegistryImpl the lookup key is the principal, whose equality is based on the user id.
     */
    public void expireUserSessions(Integer userId) {
        if (userId == null) {
            return;
        }
        userRepository.findById(userId).ifPresent(user -> {
            CustomUserDetails principal = CustomUserDetails.from(user);
            for (SessionInformation sessionInfo : sessionRegistry.getAllSessions(principal, false)) {
                sessionInfo.expireNow();
            }
        });
    }
}
