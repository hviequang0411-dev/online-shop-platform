package spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.dto.ProfileViewDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.dto.request.ProfileEditRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.mapper.ProfileMapper;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Staff;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.CustomerRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.StaffRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ProfileService {
    private final CustomerRepository customerRepository;
    private final StaffRepository staffRepository;
    private final UserRepository userRepository;
    private final ProfileMapper profileMapper;

    public ProfileViewDto getProfileView(User user) {
        Customer customer = null;
        Staff staff = null;
        switch (user.getRole()) {
            case CUSTOMER -> customer = customerRepository.findByUser(user).orElse(null);
            case STAFF, ADMIN -> staff = staffRepository.findByUser(user).orElse(null);
        }
        return profileMapper.mapUserToProfileView(user, customer, staff);
    }

    public ProfileViewDto getProfileView(Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy người dùng"));
        return getProfileView(user);
    }

    public User getUserById(Integer userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy người dùng"));
    }

    @Transactional
    public User updateProfile(User currentUser, ProfileEditRequest request) {
        if (isUsernameExists(request.getUsername(), currentUser.getUser_id())) {
            throw new RuntimeException("Username đã tồn tại");
        }

        if (isEmailExists(request.getEmail(), currentUser.getUser_id())) {
            throw new RuntimeException("Email đã tồn tại");
        }

        User managedUser = userRepository.findById(currentUser.getUser_id())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy người dùng"));
        managedUser.setUsername(request.getUsername());
        managedUser.setEmail(request.getEmail());
        managedUser.setPhoneNumber(request.getPhoneNumber());
        managedUser.setAddress1(request.getAddress1());
        managedUser.setAddress2(request.getAddress2());
        User savedUser = userRepository.save(managedUser);

        customerRepository.findByUser(savedUser).ifPresent(customer -> {
            customer.setFirstname(request.getFirstname());
            customer.setLastname(request.getLastname());
            customerRepository.save(customer);
        });

        staffRepository.findByUser(savedUser).ifPresent(staff -> {
            staff.setFirstname(request.getFirstname());
            staff.setLastname(request.getLastname());
            staffRepository.save(staff);
        });

        return savedUser;
    }

    private boolean isUsernameExists(String username, Integer excludeUserId) {
        return userRepository.findByUsername(username)
                .map(user -> !user.getUser_id().equals(excludeUserId))
                .orElse(false);
    }

    private boolean isEmailExists(String email, Integer excludeUserId) {
        return userRepository.findByEmail(email)
                .map(user -> !user.getUser_id().equals(excludeUserId))
                .orElse(false);
    }
}
