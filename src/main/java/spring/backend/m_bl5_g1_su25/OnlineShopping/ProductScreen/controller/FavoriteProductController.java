package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.controller;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.FavoriteService;

import java.util.List;

@Controller
@RequestMapping("/favoriteScreen")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FavoriteProductController {
    @Autowired
    FavoriteService favoriteService;

    @GetMapping("/favorite")
    public String favoriteProducts(Model model, @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        List<Product> favoriteProducts = favoriteService.getFavoriteProducts(currentUser.getUsername());
        model.addAttribute("favoriteProducts", favoriteProducts);
        if (favoriteProducts.isEmpty()) {
            model.addAttribute("message", "You don't have any favorite products");
        }
        return "/favoriteScreen/favorite";
    }

    @PostMapping("/add/{productId}")
    public String addFavorite(@PathVariable Integer productId,
                              @AuthenticationPrincipal CustomUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        try {
            favoriteService.addFavoriteProduct(currentUser.getUsername(), productId);
            redirectAttributes.addFlashAttribute("successMessage", "Product added to your favorites!");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error: " + e.getMessage());
        }
        return "redirect:/product/detailproduct/" + productId;
    }

    @PostMapping("/delete/{productId}")
    public String deleteFavorite(@PathVariable Integer productId,
                                 @AuthenticationPrincipal CustomUserDetails currentUser,
                                 RedirectAttributes redirectAttributes) {
        if (currentUser == null) {
            return "redirect:/authority/signin";
        }
        try {
            favoriteService.deleteFavoriteProduct(currentUser.getUsername(), productId);
            redirectAttributes.addFlashAttribute("successMessage", "Product removed from your favorites!");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error: " + e.getMessage());
        }
        return "redirect:/favoriteScreen/favorite";
    }
}
