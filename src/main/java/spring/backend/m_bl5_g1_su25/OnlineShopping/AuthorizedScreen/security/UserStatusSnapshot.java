package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * The account fields UserStatusRefreshFilter needs, cached briefly in Redis. The temporary lock is kept as
 * a timestamp and compared at read time, so a cached snapshot never reports an expired lock as active.
 */
public record UserStatusSnapshot(Role role, UserStatus status, boolean deleted, LocalDateTime lockedUntil)
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public static UserStatusSnapshot from(User user) {
        return new UserStatusSnapshot(
                user.getRole(),
                user.getStatus(),
                Boolean.TRUE.equals(user.getIsDeleted()),
                user.getLockedUntil()
        );
    }

    public boolean canUseSession(LocalDateTime now) {
        return !deleted
                && status == UserStatus.ACTIVE
                && (lockedUntil == null || !lockedUntil.isAfter(now));
    }
}
