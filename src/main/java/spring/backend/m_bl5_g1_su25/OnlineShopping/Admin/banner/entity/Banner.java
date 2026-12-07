package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "banner")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Banner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "banner_id")
    Integer bannerId;

    @Column(nullable = false, length = 150)
    String title;

    @Column(length = 255)
    String subtitle;

    @Column(name = "image_url", nullable = false, length = 500)
    String imageUrl;

    @Column(name = "link_url", length = 500)
    String linkUrl;

    @Builder.Default
    @Column(nullable = false, length = 40)
    String position = "HOME_HERO";

    @Builder.Default
    @Column(name = "sort_order", nullable = false)
    Integer sortOrder = 0;

    @Builder.Default
    @Column(nullable = false)
    Boolean active = true;

    @Column(name = "starts_at")
    LocalDateTime startsAt;

    @Column(name = "ends_at")
    LocalDateTime endsAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    LocalDateTime createdAt;
}
