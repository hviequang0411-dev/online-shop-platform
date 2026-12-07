package spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.WardRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Profile.dto.request.UserAddressRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Ward;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserAddressRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserAddressService {

    private final UserAddressRepository addressRepository;
    private final UserRepository userRepository;
    private final WardRepository wardRepository;

    @Transactional(readOnly = true)
    public List<UserAddress> getAddressesForUser(Integer userId) {
        return addressRepository.findByUserIdWithLocation(userId);
    }

    @Transactional(readOnly = true)
    public Optional<UserAddress> findDefaultForUser(Integer userId) {
        return addressRepository.findDefaultByUserId(userId);
    }

    @Transactional(readOnly = true)
    public UserAddress getOwnedAddress(Integer userId, Integer addressId) {
        UserAddress address = addressRepository.findByIdWithLocation(addressId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy địa chỉ nhận hàng"));
        if (address.getUser() == null || !address.getUser().getUser_id().equals(userId)) {
            throw new AccessDeniedException("Bạn không có quyền truy cập địa chỉ này");
        }
        return address;
    }

    @Transactional
    public UserAddress createAddress(Integer userId, UserAddressRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));
        Ward ward = wardRepository.findById(request.getWardCode().trim())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phường/xã"));

        List<UserAddress> existing = addressRepository.findByUserIdWithLocation(userId);
        boolean makeDefault = existing.isEmpty() || request.isDefaultAddress();
        if (makeDefault) {
            addressRepository.clearDefaultForUser(userId);
        }

        UserAddress address = UserAddress.builder()
                .user(user)
                .label(normalizeLabel(request.getLabel()))
                .recipientName(request.getRecipientName().trim())
                .phoneNumber(request.getPhoneNumber().trim())
                .streetAddress(request.getStreetAddress().trim())
                .ward(ward)
                .isDefault(makeDefault)
                .build();
        return addressRepository.save(address);
    }

    @Transactional
    public UserAddress updateAddress(Integer userId, Integer addressId, UserAddressRequest request) {
        UserAddress address = getOwnedAddress(userId, addressId);
        Ward ward = wardRepository.findById(request.getWardCode().trim())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phường/xã"));

        if (request.isDefaultAddress() && !address.isDefault()) {
            addressRepository.clearDefaultForUser(userId);
            address.setDefault(true);
        }

        address.setLabel(normalizeLabel(request.getLabel()));
        address.setRecipientName(request.getRecipientName().trim());
        address.setPhoneNumber(request.getPhoneNumber().trim());
        address.setStreetAddress(request.getStreetAddress().trim());
        address.setWard(ward);
        return addressRepository.save(address);
    }

    @Transactional
    public void setDefault(Integer userId, Integer addressId) {
        UserAddress address = getOwnedAddress(userId, addressId);
        addressRepository.clearDefaultForUser(userId);
        address.setDefault(true);
        addressRepository.save(address);
    }

    @Transactional
    public void deleteAddress(Integer userId, Integer addressId) {
        UserAddress address = getOwnedAddress(userId, addressId);
        boolean wasDefault = address.isDefault();
        addressRepository.delete(address);

        if (wasDefault) {
            List<UserAddress> remaining = addressRepository.findByUserIdWithLocation(userId);
            if (!remaining.isEmpty()) {
                UserAddress nextDefault = remaining.get(0);
                nextDefault.setDefault(true);
                addressRepository.save(nextDefault);
            }
        }
    }

    private String normalizeLabel(String label) {
        if (label == null || label.isBlank()) {
            return null;
        }
        String trimmed = label.trim();
        return trimmed.length() > 50 ? trimmed.substring(0, 50) : trimmed;
    }
}
