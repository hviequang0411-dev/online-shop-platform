package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.dto.request.SignUpRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

@Mapper(componentModel = "spring")
public interface AuthorizedMapper {

    @Mapping(target = "user_id", ignore = true)
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "isDeleted", constant = "false")
    @Mapping(target = "role", expression = "java(spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role.CUSTOMER)")
    @Mapping(target = "status", expression = "java(spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus.ACTIVE)")
    @Mapping(target = "address1", ignore = true)
    @Mapping(target = "address2", ignore = true)
    @Mapping(target = "failedLoginAttempts", ignore = true)
    @Mapping(target = "lockedUntil", ignore = true)
    User toUser(SignUpRequest request);

    @Mapping(target = "customer_id", ignore = true)
    @Mapping(target = "user", ignore = true)
    Customer toCustomer(SignUpRequest request);
}
