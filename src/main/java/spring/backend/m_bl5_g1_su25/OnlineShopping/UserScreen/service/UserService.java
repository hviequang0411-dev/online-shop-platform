package spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.service.AuditLogService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.SessionInvalidationService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.dto.response.UserResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Staff;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.mapper.UserMapper;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.CustomerRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.StaffRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final StaffRepository staffRepository;
    private final UserMapper userMapper;
    private final EntityManager entityManager;
    private final SessionInvalidationService sessionInvalidationService;
    private final CacheEvictor cacheEvictor;
    private final AuditLogService auditLogService;

    public Page<UserResponse> filterUsers(String username, Role role, UserStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());

        Page<User> result;

        if (role != null && status != null) {
            result = userRepository.findByUsernameContainingIgnoreCaseAndRoleAndStatus(
                    username != null ? username : "",
                    role,
                    status,
                    pageable
            );
        } else if (role != null) {
            result = userRepository.findByUsernameContainingIgnoreCaseAndRole(
                    username != null ? username : "",
                    role,
                    pageable
            );
        } else if (status != null) {
            result = userRepository.findByUsernameContainingIgnoreCaseAndStatus(
                    username != null ? username : "",
                    status,
                    pageable
            );
        } else {
            result = userRepository.findByUsernameContainingIgnoreCase(
                    username != null ? username : "",
                    pageable
            );
        }

        return result.map(userMapper::toUserResponse);
    }

    public UserResponse getUserById(Integer id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + id));
        return userMapper.toUserResponse(user);
    }

    @Transactional
    public void updateUserStatus(Integer id, UserStatus status) {
        User user = entityManager.find(User.class, id);
        if (user == null) {
            throw new RuntimeException("User not found with id: " + id);
        }

        UserStatus previousStatus = user.getStatus();
        user.setStatus(status);
        if (status == UserStatus.ACTIVE) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
        }
        entityManager.merge(user);
        cacheEvictor.userStatusChanged(id);
        auditLogService.record("USER_STATUS_UPDATE", "USER", id,
                Map.of("username", user.getUsername(),
                        "fromStatus", previousStatus.name(),
                        "toStatus", status.name()));

        if (status != UserStatus.ACTIVE) {
            sessionInvalidationService.expireUserSessions(id);
        }
    }

    @Transactional
    public void updateUserRole(Integer id, Role newRole) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + id));

        Role previousRole = user.getRole();
        user.setRole(newRole);
        userRepository.save(user);

        if ((newRole == Role.STAFF || newRole == Role.ADMIN) && staffRepository.findByUser(user).isEmpty()) {
            Customer oldCustomer = customerRepository.findByUser(user).orElse(null);
            Staff staff = Staff.builder()
                    .user(user)
                    .firstname(oldCustomer != null ? oldCustomer.getFirstname() : "N/A")
                    .lastname(oldCustomer != null ? oldCustomer.getLastname() : "N/A")
                    .build();
            staffRepository.save(staff);
        }

        if (newRole == Role.CUSTOMER && customerRepository.findByUser(user).isEmpty()) {
            Staff oldStaff = staffRepository.findByUser(user).orElse(null);
            Customer customer = Customer.builder()
                    .user(user)
                    .firstname(oldStaff != null ? oldStaff.getFirstname() : "N/A")
                    .lastname(oldStaff != null ? oldStaff.getLastname() : "N/A")
                    .build();
            customerRepository.save(customer);
        }

        cacheEvictor.userStatusChanged(id);
        auditLogService.record("USER_ROLE_UPDATE", "USER", id,
                Map.of("username", user.getUsername(),
                        "fromRole", previousRole.name(),
                        "toRole", newRole.name()));
        if (previousRole != newRole) {
            sessionInvalidationService.expireUserSessions(id);
        }
    }
}
