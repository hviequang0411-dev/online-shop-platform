package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.Status;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.text.VietnameseTextUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "Product")
@EntityListeners(CatalogCacheListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Integer product_id;

    @Column(nullable = false, length = 255)
    String name;

    @Column(nullable = false, columnDefinition = "TEXT")
    String description;

    @Column(length = 255)
    String slug;

    @Column(name = "search_text", columnDefinition = "TEXT")
    String searchText;

    @Column(length = 255)
    String instruc;

    @Column(length = 255)
    String feature;

    @Column(length = 255)
    String expiry;

    @Column(length = 255)
    String origin;

    @Column(nullable = false, precision = 18, scale = 2)
    BigDecimal price;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id")
    Supplier supplier;

    @Column()
    Integer quantity;

    @Column(nullable = false)
    Integer minQuantity = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    Status status = Status.IN_STOCK;

    @Column(length = 255)
    String imageUrl;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    LocalDateTime updatedAt;

    @ManyToMany
    @JoinTable(name = "product_category", joinColumns = @JoinColumn(name = "product_id"), inverseJoinColumns = @JoinColumn(name = "category_id"))
    private Set<Category> categories = new HashSet<>();

    @Column(nullable = false, precision = 18, scale = 2)
    BigDecimal importPrice;

    @Column(nullable = false, precision = 18, scale = 2)
    BigDecimal salePrice;

    @Column(length = 255)
    String brand;

    double rating;

    int discount;

    @Column(length = 50)
    String sku;

    int reviewCount;

    int soldCount;

    @Column(name = "weight_grams", nullable = false)
    Integer weightGrams = 500;

    @Version
    @Column(nullable = false)
    Long version = 0L;

    @Transient
    private Map<String, String> additionalProperties = new HashMap<>();

    @PrePersist
    @PreUpdate
    void syncSlugAndSearchText() {
        slug = VietnameseTextUtils.toSlug(name);
        searchText = VietnameseTextUtils.buildSearchText(name, brand, description);
    }

    /**
     * The price the customer pays and every page shows: the sale price when it is a
     * real reduction,
     * otherwise the list price.
     */
    public BigDecimal getEffectivePrice() {
        if (salePrice != null && salePrice.signum() > 0 && price != null && salePrice.compareTo(price) < 0) {
            return salePrice;
        }
        return price;
    }

    public boolean isOnSale() {
        return getEffectivePrice() != null && price != null && getEffectivePrice().compareTo(price) < 0;
    }

    public int getWeightGramsOrDefault() {
        return (weightGrams != null && weightGrams > 0) ? weightGrams : 500;
    }

    public void setAdditionalProperty(String key, String value) {
        this.additionalProperties.put(key, value);
    }

    public String getAdditionalProperty(String key) {
        return this.additionalProperties.get(key);
    }
}
