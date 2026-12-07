package spring.backend.m_bl5_g1_su25.OnlineShopping.HomeScreen.controller;

import jakarta.servlet.http.HttpSession;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.service.BannerService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.HomeScreen.service.HomeService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.ProductResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.FavoriteService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Review.service.RecentlyViewedService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

import java.util.List;
import java.util.Set;

@Controller
@RequiredArgsConstructor
@RequestMapping("/guest")
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class HomeController {
    static final String DEFAULT_SORT = "createdAt,desc";
    static final Set<String> SORT_FIELDS = Set.of("createdAt", "price", "soldCount", "name", "rating");

    HomeService homeService;
    FavoriteService favoriteService;
    RecentlyViewedService recentlyViewedService;
    BannerService bannerService;

    @GetMapping
    public String getAll(Model model,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "10") int size,
                         @AuthenticationPrincipal CustomUserDetails currentUser,
                         HttpSession session,
                         @RequestParam(name = "sort", required = false, defaultValue = DEFAULT_SORT) String sort) {
        page = PageParams.page(page);
        size = PageParams.size(size);
        sort = PageParams.sortSpec(sort, SORT_FIELDS, DEFAULT_SORT);

        ProductResponse latest = homeService
                .findFirstByOrderByCreatedDateDesc()
                .orElse(null);
        model.addAttribute("latestProduct", latest);
        List<ProductResponse> product5 = homeService.getFiveProductsHottest();
        model.addAttribute("product5", product5);
        Page<ProductResponse> products = homeService.findAllProduct(page, size, sort);
        model.addAttribute("products", products);
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", products.getTotalPages());
        model.addAttribute("totalItems", products.getTotalElements());
        model.addAttribute("pageSize", size);
        model.addAttribute("content", products.getContent());
        model.addAttribute("currentSort", sort);

        if (currentUser != null) {
            List<Product> favoriteProducts = favoriteService.getFavoriteProducts(currentUser.getUsername());
            model.addAttribute("homeFavorite", favoriteProducts);
        }
        List<Product> recentlyViewed = recentlyViewedService.getRecentlyViewedProducts(session, null, 8);
        model.addAttribute("recentlyViewedProducts", recentlyViewed);
        model.addAttribute("banners", bannerService.getActiveHomeBanners());
        return "homeScreen/Home";
    }

    @GetMapping("/filter")
    public String filterProduct(@RequestParam(name = "keyword", required = false) String keyword,
                                Model model,
                                @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "10") int size,
                                @RequestParam(name = "sort", required = false, defaultValue = DEFAULT_SORT) String sort) {
        page = PageParams.page(page);
        size = PageParams.size(size);
        sort = PageParams.sortSpec(sort, SORT_FIELDS, DEFAULT_SORT);
        Pageable pageable = PageRequest.of(page, size);
        Page<ProductResponse> products = Page.empty();
        if (StringUtils.hasText(keyword)) {
            products = homeService.getProductsByName(pageable, keyword);
        } else {
            products = homeService.findAllProduct(page, size, sort);
        }
        model.addAttribute("products", products);
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", products.getTotalPages());
        model.addAttribute("totalItems", products.getTotalElements());
        model.addAttribute("pageSize", size);
        model.addAttribute("content", products.getContent());
        model.addAttribute("keyword", keyword);
        return "homeScreen/Home";
    }
}
