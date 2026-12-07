package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.service.AuditLogService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.request.ProductSearchCriteria;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.CategoryDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.ProductDetailView;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.ProductImageDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.ProductImage;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.CategoryRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductImageRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheNames;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;
import spring.backend.m_bl5_g1_su25.OnlineShopping.storage.ImageThumbnailService;

import java.math.BigDecimal;
import java.util.*;

@Service
public class ProductService {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private ProductImageRepository productImageRepository;

    @Autowired
    private ProductSearchService productSearchService;

    @Autowired
    private AuditLogService auditLogService;

    public Page<Product> getProducts(String search, String category, int page, int size,
            String sortField, String sortDir) {
        if (search != null && search.trim().isEmpty())
            search = null;
        if (category != null && category.trim().isEmpty())
            category = null;

        Sort sort = Sort.by("product_id").descending();
        Pageable pageable = PageRequest.of(page - 1, size, sort);
        return productRepository.searchProducts(search, category, pageable);
    }

    public Map<String, Long> getStats() {
        Map<String, Long> stats = new HashMap<>();
        stats.put("totalProducts", productRepository.count());
        stats.put("inStock", productRepository.countByQuantityGreaterThan(0));
        stats.put("lowStock", productRepository.countByQuantityBetween(1, 5));
        stats.put("outOfStock", productRepository.countByQuantity(0));
        return stats;
    }

    public Product getProductById(Integer id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy sản phẩm ID: " + id));
    }

    public List<Product> findAll() {
        return productRepository.findAll();
    }

    public List<Product> findByCategoryName(String categoryName) {
        return productRepository.findByCategories_Name(categoryName);
    }

    public List<CategoryDto> getAllCategories() {
        return categoryService.getAllCategories();
    }

    public Product saveProduct(Product product) {
        boolean isUpdate = product.getProduct_id() != null;
        Product saved = productRepository.save(product);
        if (isUpdate) {
            auditLogService.record("PRODUCT_UPDATE", "PRODUCT", saved.getProduct_id(),
                    Map.of(
                            "name", saved.getName(),
                            "price", saved.getPrice() != null ? saved.getPrice() : BigDecimal.ZERO,
                            "salePrice", saved.getSalePrice() != null ? saved.getSalePrice() : BigDecimal.ZERO,
                            "quantity", saved.getQuantity() != null ? saved.getQuantity() : 0));
        }
        return saved;
    }

    @Transactional
    public void addGalleryImages(Product product, List<ImageThumbnailService.StoredImagePair> pairs) {
        if (product == null || pairs == null || pairs.isEmpty()) {
            return;
        }
        int nextOrder = productImageRepository.findByProductIdOrdered(product.getProduct_id()).size();
        for (ImageThumbnailService.StoredImagePair pair : pairs) {
            productImageRepository.save(ProductImage.builder()
                    .product(product)
                    .url(pair.url())
                    .thumbnailUrl(pair.thumbnailUrl())
                    .sortOrder(nextOrder++)
                    .build());
        }
    }

    public Page<Product> filterProducts(
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Integer categoryId,
            String brand,
            String keyword,
            String sortBy,
            int page,
            int size) {
        return filterProducts(minPrice, maxPrice, categoryId, brand, keyword, null, sortBy, page, size);
    }

    public Page<Product> filterProducts(
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Integer categoryId,
            String brand,
            String keyword,
            Double minRating,
            String sortBy,
            int page,
            int size) {
        return productSearchService.search(ProductSearchCriteria.builder()
                .minPrice(minPrice)
                .maxPrice(maxPrice)
                .categoryId(categoryId)
                .brand(brand)
                .keyword(keyword)
                .minRating(minRating)
                .sortBy(sortBy)
                .page(page)
                .size(size)
                .build());
    }

    public Optional<Product> findById(Integer id) {
        return productRepository.findById(id);
    }

    /**
     * Public product page data; evicted by CatalogCacheListener and on stock
     * changes. Missing ids are not cached.
     */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNames.PRODUCT_DETAIL, key = "#id", unless = "#result == null")
    public ProductDetailView getProductDetail(Integer id) {
        return productRepository.findById(id)
                .map(product -> {
                    List<CategoryDto> breadcrumb = product.getCategories().stream()
                            .min(Comparator.comparing(Category::getCategory_id))
                            .map(c -> categoryService.getBreadcrumb(c.getCategory_id()))
                            .orElse(List.of());
                    List<ProductImageDto> gallery = productImageRepository
                            .findByProductIdOrdered(product.getProduct_id())
                            .stream()
                            .map(ProductImageDto::from)
                            .toList();
                    return ProductDetailView.from(product, breadcrumb, gallery);
                })
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public Page<Product> findRelatedProducts(Integer productId, int page, int size) {
        Product target = productRepository.findById(productId).orElse(null);
        if (target == null || target.getEffectivePrice() == null) {
            return Page.empty();
        }
        BigDecimal effectivePrice = target.getEffectivePrice();
        BigDecimal minPrice = effectivePrice.multiply(new BigDecimal("0.70"));
        BigDecimal maxPrice = effectivePrice.multiply(new BigDecimal("1.30"));
        return productRepository.findRelatedProducts(productId, minPrice, maxPrice, PageParams.of(page, size));
    }

    public void importProducts(List<Product> importedProducts) {
        for (Product p : importedProducts) {
            Product existing = productRepository.findById(p.getProduct_id())
                    .orElseThrow(() -> new RuntimeException("Product not found: " + p.getProduct_id()));
            existing.setQuantity(existing.getQuantity() + p.getQuantity());
            productRepository.save(existing);
            auditLogService.record("STOCK_IMPORT", "PRODUCT", existing.getProduct_id(),
                    Map.of("addedQuantity", p.getQuantity(), "newQuantity", existing.getQuantity()));
        }
    }

    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    @Transactional
    public void updateQuantity(Integer productId, Integer quantity) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        product.setQuantity(product.getQuantity() + quantity);
        productRepository.save(product);
    }

    public Page<Product> findByCategoryIds(List<Integer> categoryIds, Pageable pageable) {
        return productRepository.findByCategoryIds(categoryIds, pageable);
    }

    public List<Product> findBestSeller(int limit) {
        return productRepository.findBestSeller(PageRequest.of(0, limit));
    }

    public Category getCategoryById(Integer categoryId) {
        return categoryRepository.findById(categoryId).orElse(null);
    }

    public List<String> getDistinctBrands() {
        return productRepository.getBrand();
    }
}
