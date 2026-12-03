package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;

@Getter
@EqualsAndHashCode(of = "userId")
public class CustomUserDetails implements UserDetails, CredentialsContainer, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Integer userId;
    private final String username;
    private final String email;
    // Not final: erased after authentication so the hash is not serialized into the (Redis) session.
    private String password;
    private final Role role;
    private final UserStatus status;
    private final boolean deleted;
    private final boolean accountNonLocked;

    public CustomUserDetails(Integer userId,
                             String username,
                             String email,
                             String password,
                             Role role,
                             UserStatus status,
                             boolean deleted,
                             boolean accountNonLocked) {
        this.userId = userId;
        this.username = username;
        this.email = email;
        this.password = password;
        this.role = role;
        this.status = status;
        this.deleted = deleted;
        this.accountNonLocked = accountNonLocked;
    }

    public static CustomUserDetails from(User user) {
        return from(user, true);
    }

    public static CustomUserDetails from(User user, boolean accountNonLocked) {
        return new CustomUserDetails(
                user.getUser_id(),
                user.getUsername(),
                user.getEmail(),
                user.getPassword(),
                user.getRole(),
                user.getStatus(),
                Boolean.TRUE.equals(user.getIsDeleted()),
                accountNonLocked
        );
    }

    public Integer getUser_id() {
        return userId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public void eraseCredentials() {
        this.password = null;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return accountNonLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return !deleted && status == UserStatus.ACTIVE;
    }
}
