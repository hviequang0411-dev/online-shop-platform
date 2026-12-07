package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.text.VietnameseTextUtils;

import java.util.HashSet;
import java.util.Set;

@Entity
@FieldDefaults(level = AccessLevel.PRIVATE)
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Table(name = "Category")
@EntityListeners(CatalogCacheListener.class)
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Integer category_id;

    @Column(length = 100, nullable = false)
    String name;

    @Column(name = "parent_id")
    Integer parentId;

    @Column(length = 150, unique = true)
    String slug;

    @Builder.Default
    @ManyToMany(mappedBy = "categories", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private Set<Product> products = new HashSet<>();

    @PrePersist
    @PreUpdate
    void ensureSlug() {
        if (slug == null || slug.isBlank()) {
            slug = VietnameseTextUtils.toSlug(name);
        }
    }
}
