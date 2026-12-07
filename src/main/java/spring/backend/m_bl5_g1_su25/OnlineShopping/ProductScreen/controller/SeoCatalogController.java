package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.controller;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.ProductDetailView;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.dto.ReviewStarCountDto;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.entity.ProductReview;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service.ProductReviewService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service.RecentlyViewedService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.text.VietnameseTextUtils;

import java.util.ArrayList;
import java.util.List;

@Controller
public class SeoCatalogController {

    private final ProductService productService;
    private final ProductReviewService reviewService;
    private final RecentlyViewedService recentlyViewedService;
    private final String baseUrl;

    public SeoCatalogController(ProductService productService,
                                ProductReviewService reviewService,
                                RecentlyViewedService recentlyViewedService,
                                @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.productService = productService;
        this.reviewService = reviewService;
        this.recentlyViewedService = recentlyViewedService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @GetMapping("/p/{slugAndId}")
    public ModelAndView canonicalProductDetail(
            @PathVariable String slugAndId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "4") int size,
            @RequestParam(defaultValue = "false") boolean withImages,
            @RequestParam(required = false) Integer star,
            @RequestParam(defaultValue = "0") int reviewPage,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session) {
        int dashIdx = slugAndId.lastIndexOf('-');
        if (dashIdx < 0 || dashIdx == slugAndId.length() - 1) {
            return notFoundView("Đường dẫn sản phẩm không hợp lệ");
        }
        Integer id;
        try {
            id = Integer.parseInt(slugAndId.substring(dashIdx + 1));
        } catch (NumberFormatException ex) {
            return notFoundView("Không tìm thấy sản phẩm");
        }

        ProductDetailView product = productService.getProductDetail(id);
        if (product == null) {
            return notFoundView("Product not found with id: " + id);
        }

        String requestedSlug = slugAndId.substring(0, dashIdx);
        if (!requestedSlug.equals(product.getSlug())) {
            RedirectView redirect = new RedirectView(product.getCanonicalPath());
            redirect.setStatusCode(HttpStatus.MOVED_PERMANENTLY);
            return new ModelAndView(redirect);
        }

        recentlyViewedService.recordView(session, id);

        Page<Product> relatedProducts = productService.findRelatedProducts(id, page, size);
        int totalPages = relatedProducts.getTotalPages();
        List<Integer> pageNumbers = new ArrayList<>();
        for (int i = 0; i < totalPages; i++) {
            pageNumbers.add(i);
        }

        ReviewStarCountDto reviewSummary = reviewService.getRatingSummary(id);
        Page<ProductReview> reviewPageData = reviewService.getVisibleReviews(id, withImages, star, reviewPage, 5);
        Integer eligibleOrderId = currentUser != null
                ? reviewService.findEligibleOrderIdForProduct(currentUser.getUserId(), id)
                : null;
        List<Product> recentlyViewedProducts = recentlyViewedService.getRecentlyViewedProducts(session, id, 8);

        ModelAndView mav = new ModelAndView("product/detail");
        mav.addObject("product", product);
        mav.addObject("relatedProducts", relatedProducts.getContent());
        mav.addObject("pageNumbers", pageNumbers);
        mav.addObject("currentPage", page);
        mav.addObject("canonicalUrl", baseUrl + product.getCanonicalPath());
        mav.addObject("metaDescription", summarize(product.getDescription()));
        mav.addObject("ogImage", resolveAbsoluteUrl(product.getImageUrl()));
        mav.addObject("reviewSummary", reviewSummary);
        mav.addObject("reviewPageData", reviewPageData);
        mav.addObject("withImages", withImages);
        mav.addObject("reviewStar", star);
        mav.addObject("eligibleOrderId", eligibleOrderId);
        mav.addObject("recentlyViewedProducts", recentlyViewedProducts);
        return mav;
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    @ResponseBody
    public String sitemap() {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        appendUrl(xml, baseUrl + "/guest");
        appendUrl(xml, baseUrl + "/product/list");
        for (Product product : productService.getAllProducts()) {
            String slug = (product.getSlug() != null && !product.getSlug().isBlank())
                    ? product.getSlug()
                    : VietnameseTextUtils.toSlug(product.getName());
            appendUrl(xml, baseUrl + "/p/" + escapeXml(slug) + "-" + product.getProduct_id());
        }
        xml.append("</urlset>\n");
        return xml.toString();
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    @ResponseBody
    public String robots() {
        return "User-agent: *\nAllow: /\nSitemap: " + baseUrl + "/sitemap.xml\n";
    }

    private ModelAndView notFoundView(String msg) {
        ModelAndView notFound = new ModelAndView("error/404");
        notFound.setStatus(HttpStatus.NOT_FOUND);
        notFound.addObject("errorMessage", msg);
        return notFound;
    }

    private String resolveAbsoluteUrl(String url) {
        if (url == null || url.isBlank()) {
            return baseUrl + "/images/default.jpg";
        }
        return url.startsWith("http") ? url : baseUrl + (url.startsWith("/") ? url : "/" + url);
    }

    private static String summarize(String text) {
        if (text == null || text.isBlank()) {
            return "Mua sắm sản phẩm chính hãng tại AuraShop";
        }
        String collapsed = text.replaceAll("\\s+", " ").trim();
        return collapsed.length() <= 160 ? collapsed : collapsed.substring(0, 157) + "...";
    }

    private static void appendUrl(StringBuilder xml, String loc) {
        xml.append("  <url><loc>").append(escapeXml(loc)).append("</loc></url>\n");
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
