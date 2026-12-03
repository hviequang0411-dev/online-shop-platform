package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    private final UserRepository userRepository;
    private final CacheEvictor cacheEvictor;

    @Value("${app.security.login.max-attempts:5}")
    private int maxAttempts;

    @Value("${app.security.login.lock-duration-minutes:15}")
    private int lockDurationMinutes;

    public boolean isLocked(User user) {
        if (user == null || user.getLockedUntil() == null) {
            return false;
        }
        return user.getLockedUntil().isAfter(LocalDateTime.now());
    }

    @Transactional
    public boolean recordFailedAttempt(String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        User user = userRepository.findByUsername(username.trim()).orElse(null);
        if (user == null) {
            return false;
        }

        LocalDateTime now = LocalDateTime.now();
        if (user.getLockedUntil() != null && !user.getLockedUntil().isAfter(now)) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
        }

        int attempts = (user.getFailedLoginAttempts() == null ? 0 : user.getFailedLoginAttempts()) + 1;
        user.setFailedLoginAttempts(attempts);

        boolean locked = attempts >= maxAttempts;
        if (locked) {
            user.setLockedUntil(now.plusMinutes(lockDurationMinutes));
        }
        userRepository.save(user);
        cacheEvictor.userStatusChanged(user.getUser_id());
        return locked;
    }

    @Transactional
    public void resetAttempts(String username) {
        if (username == null || username.isBlank()) {
            return;
        }
        userRepository.findByUsername(username.trim()).ifPresent(user -> {
            if ((user.getFailedLoginAttempts() != null && user.getFailedLoginAttempts() > 0)
                    || user.getLockedUntil() != null) {
                user.setFailedLoginAttempts(0);
                user.setLockedUntil(null);
                userRepository.save(user);
                cacheEvictor.userStatusChanged(user.getUser_id());
            }
        });
    }
}
