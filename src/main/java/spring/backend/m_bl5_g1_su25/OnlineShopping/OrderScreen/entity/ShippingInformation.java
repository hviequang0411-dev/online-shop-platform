package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Embeddable
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ShippingInformation {
    @Column(nullable = false, length = 255)
    String recipientName;

    @Column(nullable = false, length = 255)
    String phoneNumber;

    @Column(nullable = false, length = 255)
    String streetAddress;

    @Column(nullable = false, length = 255)
    String wardName;

    @Column(length = 255)
    String districtName;

    @Column(nullable = false, length = 255)
    String provinceName;
}
