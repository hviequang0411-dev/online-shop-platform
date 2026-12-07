package spring.backend.m_bl5_g1_su25.OnlineShopping;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.OrderDetail;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.ShippingInformation;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderDetailRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.entity.Payment;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.repository.PaymentRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.CategoryRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.dto.ReviewStarCountDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.entity.ProductReview;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service.ProductReviewService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service.RecentlyViewedService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProductReviewAndInteractionIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private ProductReviewService reviewService;

    @Autowired
    private RecentlyViewedService recentlyViewedService;

    @Autowired
    private ProductService productService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderDetailRepository orderDetailRepository;

    @Test
    void nonBuyerAndUndeliveredOrdersAreRejectedWhileDeliveredBuyerCanReviewOnce() throws Exception {
        User buyer = createCustomerUser("buyer", "Password@123");
        User stranger = createCustomerUser("stranger", "Password@123");
        Product product = createProduct("Tai nghe review test", new BigDecimal("500000"), 10);

        Order pendingOrder = createOrderWithItem(buyer, product, OrderStatus.PENDING);
        Order deliveredOrder = createOrderWithItem(buyer, product, OrderStatus.DELIVERED);

        // Stranger cannot review buyer's delivered order
        assertThrows(AccessDeniedException.class, () ->
                reviewService.submitReview(
                        stranger.getUser_id(),
                        deliveredOrder.getOrder_id(),
                        product.getProduct_id(),
                        5,
                        "Good",
                        "Noi dung thu nghiem",
                        null));

        // Buyer cannot review PENDING order
        assertThrows(BusinessException.class, () ->
                reviewService.submitReview(
                        buyer.getUser_id(),
                        pendingOrder.getOrder_id(),
                        product.getProduct_id(),
                        5,
                        "Good",
                        "Chua giao hang",
                        null));

        // Unauthenticated GET /reviews redirects to sign-in; authenticated buyer sees review page
        mockMvc.perform(get("/reviews"))
                .andExpect(status().is3xxRedirection());
        Cookie buyerCookie = loginAndGetSessionCookie(buyer.getUsername(), "Password@123", "10.30.0.2");
        mockMvc.perform(get("/reviews").cookie(buyerCookie))
                .andExpect(status().isOk());

        // Buyer submits valid review for DELIVERED order
        ProductReview created = reviewService.submitReview(
                buyer.getUser_id(),
                deliveredOrder.getOrder_id(),
                product.getProduct_id(),
                4,
                "Rat hai long",
                "Dong goi can than, giao dung hen.",
                null);
        assertNotNull(created.getReviewId());

        // Duplicate review on same (order_id, product_id) is rejected
        assertThrows(BusinessException.class, () ->
                reviewService.submitReview(
                        buyer.getUser_id(),
                        deliveredOrder.getOrder_id(),
                        product.getProduct_id(),
                        5,
                        "Lai danh gia",
                        "Danh gia lan 2",
                        null));

        // Stranger POSTing via MockMvc gets 403
        mockMvc.perform(multipart("/reviews")
                        .with(csrf())
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        })
                        .cookie(loginAndGetSessionCookie(stranger.getUsername(), "Password@123", "10.30.0.1"))
                        .param("orderId", String.valueOf(deliveredOrder.getOrder_id()))
                        .param("productId", String.valueOf(product.getProduct_id()))
                        .param("rating", "5")
                        .param("content", "Cố tình đánh giá hộ"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ratingRecomputesOnAddAndHideAndFiltersByImages() throws Exception {
        User buyer1 = createCustomerUser("rev1", "Password@123");
        User buyer2 = createCustomerUser("rev2", "Password@123");
        Product product = createProduct("Ban phim co test rating", new BigDecimal("1200000"), 15);

        Order order1 = createOrderWithItem(buyer1, product, OrderStatus.COMPLETED);
        Order order2 = createOrderWithItem(buyer2, product, OrderStatus.DELIVERED);

        MockMultipartFile photo = createSamplePng("photo.png");

        ProductReview rev5 = reviewService.submitReview(
                buyer1.getUser_id(), order1.getOrder_id(), product.getProduct_id(),
                5, "Tuyet voi", "Go em tay, co anh thuc te.", photo);
        ProductReview rev3 = reviewService.submitReview(
                buyer2.getUser_id(), order2.getOrder_id(), product.getProduct_id(),
                3, "Tam on", "Giao hoi cham mot chut.", null);

        Product afterAdd = productRepository.findById(product.getProduct_id()).orElseThrow();
        assertEquals(2, afterAdd.getReviewCount());
        assertEquals(4.0, afterAdd.getRating(), 0.01);

        Page<ProductReview> imageOnly = reviewService.getVisibleReviews(
                product.getProduct_id(), true, null, 0, 10);
        assertEquals(1, imageOnly.getTotalElements());
        assertEquals(rev5.getReviewId(), imageOnly.getContent().get(0).getReviewId());

        // Hide the 3-star review -> rating must become 5.0 and count 1
        reviewService.setHidden(rev3.getReviewId(), true);
        Product afterHide = productRepository.findById(product.getProduct_id()).orElseThrow();
        assertEquals(1, afterHide.getReviewCount());
        assertEquals(5.0, afterHide.getRating(), 0.01);

        ReviewStarCountDto summary = reviewService.getRatingSummary(product.getProduct_id());
        assertEquals(1, summary.totalVisibleCount());
        assertEquals(1, summary.countForStar(5));
        assertEquals(0, summary.countForStar(3));

        // Unhide -> restores 4.0 and count 2
        reviewService.setHidden(rev3.getReviewId(), false);
        Product afterUnhide = productRepository.findById(product.getProduct_id()).orElseThrow();
        assertEquals(2, afterUnhide.getReviewCount());
        assertEquals(4.0, afterUnhide.getRating(), 0.01);
    }

    @Test
    void relatedProductsFilterBySameCategoryAndThirtyPercentPriceBandAndRecentlyViewedCapsAt20() throws Exception {
        Category catA = categoryRepository.save(Category.builder().name("CatA_" + System.nanoTime()).build());
        Category catB = categoryRepository.save(Category.builder().name("CatB_" + System.nanoTime()).build());

        Product target = createProductInCategory("Target 100k", new BigDecimal("100000"), catA);
        Product matchLow = createProductInCategory("Match 75k", new BigDecimal("75000"), catA);
        Product matchHigh = createProductInCategory("Match 125k", new BigDecimal("125000"), catA);
        createProductInCategory("Too Cheap 60k", new BigDecimal("60000"), catA);
        createProductInCategory("Too Expensive 140k", new BigDecimal("140000"), catA);
        createProductInCategory("Other Cat 100k", new BigDecimal("100000"), catB);

        Page<Product> related = productService.findRelatedProducts(target.getProduct_id(), 0, 10);
        List<Integer> relatedIds = related.getContent().stream().map(Product::getProduct_id).toList();
        assertTrue(relatedIds.contains(matchLow.getProduct_id()));
        assertTrue(relatedIds.contains(matchHigh.getProduct_id()));
        assertEquals(2, relatedIds.size());

        // Recently viewed caps at 20 and moves duplicates to front
        MockHttpSession session = new MockHttpSession();
        for (int i = 1; i <= 25; i++) {
            recentlyViewedService.recordView(session, i);
        }
        recentlyViewedService.recordView(session, 10);

        @SuppressWarnings("unchecked")
        List<Integer> ids = (List<Integer>) session.getAttribute(RecentlyViewedService.SESSION_KEY);
        assertNotNull(ids);
        assertEquals(RecentlyViewedService.MAX_ITEMS, ids.size());
        assertEquals(10, ids.get(0));
        assertEquals(25, ids.get(1));

        // Visiting SEO product page records product in session & renders reviews section
        mockMvc.perform(get(String.format("/p/%s-%d", target.getSlug(), target.getProduct_id())))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"reviews\"")));
    }

    private Order createOrderWithItem(User buyer, Product product, OrderStatus status) {
        return transactionTemplate.execute(tx -> {
            User managedUser = userRepository.findById(buyer.getUser_id()).orElseThrow();
            Customer customer = customerRepository.findById(buyer.getUser_id()).orElseThrow();
            Product managedProduct = productRepository.findById(product.getProduct_id()).orElseThrow();

            Payment payment = paymentRepository.save(Payment.builder()
                    .paymentType(PaymentType.CASH_ON_DELIVERY)
                    .user(managedUser)
                    .build());

            Order order = Order.builder()
                    .customer(customer)
                    .paymentMethod(payment)
                    .status(status)
                    .paymentStatus(status == OrderStatus.PENDING ? PaymentStatus.UNPAID : PaymentStatus.PAID)
                    .subtotal(managedProduct.getEffectivePrice())
                    .discount(BigDecimal.ZERO)
                    .shippingFee(BigDecimal.ZERO)
                    .tax(BigDecimal.ZERO)
                    .grandTotal(managedProduct.getEffectivePrice())
                    .shippingAddress("123 Duong Thu Nghiem, Ha Noi")
                    .shippingInformation(ShippingInformation.builder()
                            .recipientName("Test Buyer")
                            .phoneNumber("0901234567")
                            .streetAddress("123 Duong Thu Nghiem")
                            .wardName("Phuc Xa")
                            .districtName("Ba Dinh")
                            .provinceName("Ha Noi")
                            .build())
                    .build();
            Order savedOrder = orderRepository.save(order);

            OrderDetail detail = OrderDetail.builder()
                    .order(savedOrder)
                    .product(managedProduct)
                    .quantity(1)
                    .unitPrice(managedProduct.getEffectivePrice())
                    .lineTotal(managedProduct.getEffectivePrice())
                    .build();
            orderDetailRepository.save(detail);
            return savedOrder;
        });
    }

    private Product createProductInCategory(String name, BigDecimal price, Category category) {
        return transactionTemplate.execute(tx -> {
            Product product = createProduct(name, price, 10);
            Category managedCat = categoryRepository.findById(category.getCategory_id()).orElseThrow();
            product.getCategories().add(managedCat);
            return productRepository.save(product);
        });
    }

    private MockMultipartFile createSamplePng(String filename) throws Exception {
        BufferedImage img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(13, 148, 136));
        g.fillRect(0, 0, 100, 100);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return new MockMultipartFile("image", filename, "image/png", out.toByteArray());
    }
}
