package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheNames;

/**
 * Account status lookup for every authenticated request. Cached for app.cache.ttl.userStatus (30 s by
 * default) and evicted through CacheEvictor.userStatusChanged as soon as an admin locks/unlocks an
 * account, changes its role, or the login lockout changes.
 */
@Service
@RequiredArgsConstructor
public class UserStatusService {

    private final UserRepository userRepository;

    /** Returns null for a user that no longer exists (null is not cached). */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNames.USER_STATUS, key = "#userId", unless = "#result == null")
    public UserStatusSnapshot getStatus(Integer userId) {
        return userRepository.findById(userId).map(UserStatusSnapshot::from).orElse(null);
    }
}
