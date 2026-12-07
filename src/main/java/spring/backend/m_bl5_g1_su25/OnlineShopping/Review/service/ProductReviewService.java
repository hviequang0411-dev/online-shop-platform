package spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.service.AuditLogService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.dto.EligibleReviewItemDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.dto.ReviewStarCountDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.entity.ProductReview;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.repository.ProductReviewRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.text.VietnameseTextUtils;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;
import spring.backend.m_bl5_g1_su25.OnlineShopping.storage.ImageThumbnailService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ProductReviewService {

    private static final List<OrderStatus> REVIEWABLE_STATUSES = List.of(OrderStatus.DELIVERED, OrderStatus.COMPLETED);

    private final ProductReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final ImageThumbnailService imageThumbnailService;
    private final CacheEvictor cacheEvictor;
    private final AuditLogService auditLogService;

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public ProductReview submitReview(
            Integer userId,
            Integer orderId,
            Integer productId,
            int rating,
            String title,
            String content,
            MultipartFile image) {
        if (userId == null) {
            throw new AccessDeniedException("Bạn cần đăng nhập để đánh giá sản phẩm");
        }
        if (orderId == null || productId == null) {
            throw new BusinessException("Thiếu thông tin đơn hàng hoặc sản phẩm");
        }
        if (rating < 1 || rating > 5) {
            throw new BusinessException("Số sao đánh giá phải từ 1 đến 5");
        }
        String trimmedContent = content != null ? content.trim() : "";
        if (trimmedContent.isEmpty() || trimmedContent.length() > 2000) {
            throw new BusinessException("Nội dung đánh giá phải từ 1 đến 2000 ký tự");
        }
        String trimmedTitle = (title != null && !title.isBlank()) ? title.trim() : null;
        if (trimmedTitle != null && trimmedTitle.length() > 150) {
            trimmedTitle = trimmedTitle.substring(0, 150);
        }

        Order order = orderRepository.findByIdWithDetails(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));

        if (!isOrderOwner(order, userId)) {
            throw new AccessDeniedException("Bạn không có quyền đánh giá đơn hàng này");
        }
        if (!REVIEWABLE_STATUSES.contains(order.getStatus())) {
            throw new BusinessException("Chỉ có thể đánh giá đơn hàng đã giao thành công");
        }

        Product purchasedProduct = order.getOrderDetails().stream()
                .map(OrderDetail::getProduct)
                .filter(p -> p != null && productId.equals(p.getProduct_id()))
                .findFirst()
                .orElseThrow(() -> new BusinessException("Sản phẩm không thuộc đơn hàng này"));

        if (reviewRepository.existsByOrderIdAndProductId(orderId, productId)) {
            throw new BusinessException("Bạn đã đánh giá sản phẩm này trong đơn hàng #" + orderId);
        }

        String imageUrl = null;
        if (image != null && !image.isEmpty()) {
            imageUrl = imageThumbnailService.storeWithThumbnail(image, "reviews").url();
        }

        User user = userRepository.getReferenceById(userId);
        ProductReview review = ProductReview.builder()
                .product(purchasedProduct)
                .user(user)
                .orderId(orderId)
                .rating(rating)
                .title(trimmedTitle)
                .content(trimmedContent)
                .imageUrl(imageUrl)
                .hidden(false)
                .build();

        try {
            ProductReview saved = reviewRepository.saveAndFlush(review);
            recomputeProductRating(productId);
            return saved;
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException("Bạn đã đánh giá sản phẩm này trong đơn hàng #" + orderId);
        }
    }

    @Transactional
    public ProductReview setHidden(Integer reviewId, boolean hidden) {
        ProductReview review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đánh giá"));
        review.setHidden(hidden);
        ProductReview saved = reviewRepository.saveAndFlush(review);
        recomputeProductRating(saved.getProduct().getProduct_id());
        auditLogService.record(
                hidden ? "REVIEW_HIDE" : "REVIEW_UNHIDE",
                "PRODUCT_REVIEW",
                saved.getReviewId(),
                Map.of("productId", saved.getProduct().getProduct_id(), "hidden", hidden));
        return saved;
    }

    @Transactional
    public void recomputeProductRating(Integer productId) {
        entityManager.flush();
        ProductReviewRepository.ReviewStatsProjection stats = reviewRepository.computeVisibleStats(productId);
        long count = stats != null ? stats.getReviewCount() : 0L;
        double avg = (stats != null && count > 0) ? Math.round(stats.getAvgRating() * 10.0) / 10.0 : 0.0;
        productRepository.updateRatingSummary(productId, avg, (int) count);
        cacheEvictor.productChanged(productId);
    }

    @Transactional(readOnly = true)
    public Page<ProductReview> getVisibleReviews(Integer productId, boolean withImagesOnly, Integer starFilter,
                                                 int page, int size) {
        Integer validStar = (starFilter != null && starFilter >= 1 && starFilter <= 5) ? starFilter : null;
        return reviewRepository.findVisibleByProduct(productId, withImagesOnly, validStar, PageParams.of(page, size));
    }

    @Transactional(readOnly = true)
    public ReviewStarCountDto getRatingSummary(Integer productId) {
        ProductReviewRepository.ReviewStatsProjection stats = reviewRepository.computeVisibleStats(productId);
        long total = stats != null ? stats.getReviewCount() : 0L;
        double avg = (stats != null && total > 0) ? Math.round(stats.getAvgRating() * 10.0) / 10.0 : 0.0;
        long withImages = reviewRepository.countVisibleWithImagesByProduct(productId);

        Map<Integer, Long> counts = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            counts.put(star, 0L);
        }
        for (ProductReviewRepository.StarCountProjection row : reviewRepository.countStarsByProduct(productId)) {
            if (row.getRating() >= 1 && row.getRating() <= 5) {
                counts.put(row.getRating(), row.getTotal());
            }
        }
        return new ReviewStarCountDto(avg, total, withImages, counts);
    }

    @Transactional(readOnly = true)
    public Page<ProductReview> getMyReviews(Integer userId, Integer starFilter, String keyword, int page, int size) {
        Integer validStar = (starFilter != null && starFilter >= 1 && starFilter <= 5) ? starFilter : null;
        String cleanKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;
        return reviewRepository.findMyReviews(userId, validStar, cleanKeyword, PageParams.of(page, size));
    }

    @Transactional(readOnly = true)
    public List<EligibleReviewItemDto> getEligibleItemsForUser(Integer userId) {
        if (userId == null) {
            return List.of();
        }
        return reviewRepository.findUnreviewedDeliveredOrderDetails(userId, REVIEWABLE_STATUSES)
                .stream()
                .map(od -> {
                    Product p = od.getProduct();
                    String slug = (p.getSlug() != null && !p.getSlug().isBlank())
                            ? p.getSlug()
                            : VietnameseTextUtils.toSlug(p.getName());
                    return new EligibleReviewItemDto(
                            od.getOrder().getOrder_id(),
                            od.getOrder().getCreatedAt(),
                            p.getProduct_id(),
                            p.getName(),
                            slug,
                            p.getImageUrl(),
                            p.getEffectivePrice());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Integer findEligibleOrderIdForProduct(Integer userId, Integer productId) {
        if (userId == null || productId == null) {
            return null;
        }
        List<Integer> ids = reviewRepository.findEligibleOrderIdsForProduct(userId, productId, REVIEWABLE_STATUSES);
        return ids.isEmpty() ? null : ids.get(0);
    }

    @Transactional(readOnly = true)
    public Page<ProductReview> getReviewsForModeration(Boolean hidden, Integer starFilter, String keyword,
                                                       int page, int size) {
        Integer validStar = (starFilter != null && starFilter >= 1 && starFilter <= 5) ? starFilter : null;
        String cleanKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;
        return reviewRepository.findAllForModeration(hidden, validStar, cleanKeyword, PageParams.of(page, size));
    }

    private boolean isOrderOwner(Order order, Integer userId) {
        if (order.getCustomer() != null && userId.equals(order.getCustomer().getCustomer_id())) {
            return true;
        }
        return order.getPaymentMethod() != null
                && order.getPaymentMethod().getUser() != null
                && userId.equals(order.getPaymentMethod().getUser().getUser_id());
    }
}
