package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.Status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ProductRepository extends JpaRepository<Product, Integer>, JpaSpecificationExecutor<Product> {
    @Query("""
    SELECT DISTINCT p
    FROM Product p
    LEFT JOIN p.categories c
    WHERE (:search IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')))
      AND (
           :category IS NULL OR :category = ''
           OR LOWER(c.name) = LOWER(:category)
           OR (:category = 'LOW_STOCK' AND p.quantity BETWEEN 1 AND 5)
           OR (:category = 'OUT_OF_STOCK' AND p.quantity = 0)
      )
""")
    Page<Product> searchProducts(String search, String category, Pageable pageable);

    long countByQuantityGreaterThan(int qty);

    long countByQuantityBetween(int min, int max);

    @Query("SELECT COUNT(p) FROM Product p WHERE p.quantity = :quantity")
    long countByQuantity(int quantity);

    @Query("SELECT DISTINCT p.supplier.name FROM Product p WHERE p.supplier IS NOT NULL")
    List<String> findAllSuppliers();

    List<Product> findByCategoriesIn(Set<Category> categories);

    @Query("SELECT p FROM Product p JOIN p.categories c WHERE c.name = :name")
    List<Product> findByCategories_Name(@Param("name") String name);

    @Query("""
        SELECT DISTINCT p FROM Product p JOIN p.categories c
        WHERE c IN (SELECT c2 FROM Product pr JOIN pr.categories c2 WHERE pr.product_id = :productId)
          AND p.product_id <> :productId
          AND (CASE WHEN p.salePrice > 0 AND p.salePrice < p.price THEN p.salePrice ELSE p.price END)
              BETWEEN :minPrice AND :maxPrice
        ORDER BY p.soldCount DESC, p.product_id DESC
    """)
    Page<Product> findRelatedProducts(
            @Param("productId") Integer productId,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            Pageable pageable);

    @Query("SELECT DISTINCT p.supplier.name FROM Product p WHERE p.supplier IS NOT NULL")
    List<String> findDistinctSuppliers();

    @Query("SELECT COUNT(p) FROM Product p WHERE p.quantity > p.minQuantity")
    long countByQuantityGreaterThanMinQuantity();

    @Query("SELECT COUNT(p) FROM Product p WHERE p.quantity BETWEEN :min AND p.minQuantity")
    long countLowStockProductsByMinQuantity(@Param("min") int min);

    @Query("SELECT DISTINCT p.brand FROM Product p")
    List<String> getBrand();

    Optional<Product> findBySku(String sku);

    @Query("SELECT DISTINCT p FROM Product p JOIN p.categories c WHERE c.category_id IN :categoryIds")
    Page<Product> findByCategoryIds(@Param("categoryIds") List<Integer> categoryIds, Pageable pageable);

    @Query("SELECT p FROM Product p ORDER BY p.soldCount DESC")
    List<Product> findBestSeller(Pageable pageable);

    @Query("SELECT COUNT(p) FROM Product p")
    long countAllProducts();

    @Query("SELECT COUNT(p) FROM Product p WHERE p.quantity <= 10 AND p.quantity > 0")
    long countDashboardLowStockProducts();

    @Query("SELECT COUNT(p) FROM Product p WHERE p.quantity = 0 OR p.status = :outOfStock")
    long countOutOfStockProducts(@Param("outOfStock") Status outOfStock);

    default long countOutOfStockProducts() {
        return countOutOfStockProducts(Status.OUT_STOCK);
    }

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Product p SET p.rating = :rating, p.reviewCount = :reviewCount WHERE p.product_id = :productId")
    int updateRatingSummary(@Param("productId") Integer productId,
                            @Param("rating") double rating,
                            @Param("reviewCount") int reviewCount);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.quantity = p.quantity - :qty,
            p.soldCount = p.soldCount + :qty,
            p.version = p.version + 1
        WHERE p.product_id = :productId AND p.quantity >= :qty
    """)
    int deductStock(@Param("productId") Integer productId, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.quantity = p.quantity + :qty,
            p.soldCount = CASE WHEN p.soldCount >= :qty THEN p.soldCount - :qty ELSE 0 END,
            p.version = p.version + 1
        WHERE p.product_id = :productId
    """)
    int restoreStock(@Param("productId") Integer productId, @Param("qty") int qty);

    /**
     * Products whose slug is missing or is still the placeholder {@code sp-<id>} that V14 and the sample seed write
     * with plain SQL (which cannot run Product.syncSlugAndSearchText). Rows: product_id, name, brand, description.
     */
    @Query(value = """
        SELECT product_id, name, brand, description FROM product
        WHERE slug IS NULL OR slug = CONCAT('sp-', product_id)
    """, nativeQuery = true)
    List<Object[]> findRowsWithPlaceholderSlug();

    @Modifying
    @Query("UPDATE Product p SET p.slug = :slug, p.searchText = :searchText WHERE p.product_id = :id")
    int updateSlugAndSearchText(@Param("id") Integer id, @Param("slug") String slug, @Param("searchText") String searchText);
}
