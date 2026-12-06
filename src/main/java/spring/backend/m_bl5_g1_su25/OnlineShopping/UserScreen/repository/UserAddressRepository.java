package spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.UserAddress;

import java.util.List;
import java.util.Optional;

public interface UserAddressRepository extends JpaRepository<UserAddress, Integer> {

    @Query("""
        SELECT ua FROM UserAddress ua
        JOIN FETCH ua.ward w
        JOIN FETCH w.provinces
        WHERE ua.user.user_id = :userId
        ORDER BY ua.isDefault DESC, ua.user_address_id DESC
    """)
    List<UserAddress> findByUserIdWithLocation(@Param("userId") Integer userId);

    @Query("""
        SELECT ua FROM UserAddress ua
        JOIN FETCH ua.ward w
        JOIN FETCH w.provinces
        JOIN FETCH ua.user u
        WHERE ua.user_address_id = :addressId
    """)
    Optional<UserAddress> findByIdWithLocation(@Param("addressId") Integer addressId);

    @Query("""
        SELECT ua FROM UserAddress ua
        JOIN FETCH ua.ward w
        JOIN FETCH w.provinces
        WHERE ua.user.user_id = :userId AND ua.isDefault = true
    """)
    Optional<UserAddress> findDefaultByUserId(@Param("userId") Integer userId);

    @Modifying
    @Query("UPDATE UserAddress ua SET ua.isDefault = false WHERE ua.user.user_id = :userId AND ua.isDefault = true")
    void clearDefaultForUser(@Param("userId") Integer userId);
}
