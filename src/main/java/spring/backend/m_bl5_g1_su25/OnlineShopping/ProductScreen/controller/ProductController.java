package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;
import jakarta.validation.Valid;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.request.ProductUpdateForm;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response.ProductDetailView;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Category;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Supplier;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.CategoryService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.SupplierService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;
import spring.backend.m_bl5_g1_su25.OnlineShopping.storage.ImageThumbnailService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.storage.InvalidFileException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.stream.Collectors;
import java.util.*;

@Slf4j
@Controller
@RequestMapping("/product")
public class ProductController {

    @Autowired
    private ProductService productService;
    @Autowired
    private SupplierService supplierService;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private ImageThumbnailService imageThumbnailService;

    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    @GetMapping
    public String listProducts(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "createdAt") String sortField,
            @RequestParam(defaultValue = "desc") String sortDir,
            Model model
    ) {
        int pageSize = 10;
        Page<Product> productPage = productService.getProducts(search, category, page, pageSize, sortField, sortDir);

        model.addAttribute("products", productPage.getContent());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", productPage.getTotalPages());
        model.addAttribute("search", search);
        model.addAttribute("selectedCategory", category);
        model.addAttribute("sortField", sortField);
        model.addAttribute("sortDir", sortDir);
        model.addAttribute("stats", productService.getStats());
        model.addAttribute("categories", productService.getAllCategories());

        return "product/products_manage";
    }

    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    @GetMapping("/detail/{id}")
    public String detailProduct(@PathVariable Integer id, Model model) {
        Product product = productService.getProductById(id);
        model.addAttribute("product", product);
        List<Supplier> suppliers = supplierService.getAllSuppliers();
        model.addAttribute("suppliers", suppliers);
        return "product/Edit_detail";
    }

    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    @PostMapping("/update/{id}")
    public String updateProduct(
            @PathVariable Integer id,
            @Valid @ModelAttribute("productForm") ProductUpdateForm product,
            BindingResult bindingResult,
            @RequestParam(value = "image", required = false) MultipartFile image,
            @RequestParam(value = "galleryImages", required = false) MultipartFile[] galleryImages,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("error", "Dữ liệu không hợp lệ: " + bindingResult.getAllErrors().stream()
                    .map(DefaultMessageSourceResolvable::getDefaultMessage)
                    .distinct()
                    .collect(Collectors.joining("; ")));
            return "redirect:/product/detail/" + id;
        }
        Product existingProduct;
        try {
            existingProduct = productService.getProductById(id);
        } catch (RuntimeException e) {
            throw new ResourceNotFoundException("Sản phẩm không tồn tại");
        }
        try {
            if (existingProduct != null) {
                existingProduct.setName(product.getName());
                existingProduct.setDescription(product.getDescription());
                existingProduct.setPrice(product.getPrice());
                existingProduct.setImportPrice(product.getImportPrice());
                existingProduct.setDiscount(product.getDiscount());
                existingProduct.setQuantity(product.getQuantity());
                existingProduct.setStatus(product.getStatus());
                existingProduct.setInstruc(product.getInstruc());
                existingProduct.setFeature(product.getFeature());

                BigDecimal discountAmount = product.getPrice()
                        .multiply(BigDecimal.valueOf(product.getDiscount()))
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                existingProduct.setSalePrice(product.getPrice().subtract(discountAmount));

                if (image != null && !image.isEmpty()) {
                    ImageThumbnailService.StoredImagePair primary =
                            imageThumbnailService.storeWithThumbnail(image, "products");
                    existingProduct.setImageUrl(primary.url());
                }

                Product saved = productService.saveProduct(existingProduct);

                if (galleryImages != null && galleryImages.length > 0) {
                    List<ImageThumbnailService.StoredImagePair> savedGallery = new ArrayList<>();
                    for (MultipartFile gf : galleryImages) {
                        if (gf != null && !gf.isEmpty()) {
                            savedGallery.add(imageThumbnailService.storeWithThumbnail(gf, "products"));
                        }
                    }
                    productService.addGalleryImages(saved, savedGallery);
                }
                return "redirect:/product/detail/" + id;
            } else {
                throw new ResourceNotFoundException("Sản phẩm không tồn tại");
            }
        } catch (InvalidFileException | ResourceNotFoundException e) {
            throw e;
        } catch (Exception e) {
            log.error("Could not update product {}", id, e);
            redirectAttributes.addFlashAttribute("error", "Không cập nhật được sản phẩm, vui lòng thử lại");
            return "redirect:/product/detail/" + id;
        }
    }

    @GetMapping("/list")
    public String productList(
            @RequestParam(required = false) String priceRange,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String brands,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Double minRating,
            @RequestParam(defaultValue = "newest") String sortBy,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(name = "category_id", required = false) Integer categoryId,
            Model model
    ) {
        int safePage = PageParams.page(page);
        int safeSize = PageParams.size(size);
        String resolvedBrand = (brand != null && !brand.isBlank()) ? brand : brands;
        String selectedCategory = "Tất cả sản phẩm";
        if (categoryId != null) {
            Category categoryEntity = productService.getCategoryById(categoryId);
            if (categoryEntity != null) {
                selectedCategory = categoryEntity.getName();
            }
        }
        BigDecimal minPrice = null;
        BigDecimal maxPrice = null;

        if (priceRange != null && !priceRange.isBlank()) {
            try {
                String[] parts = priceRange.split("-");
                if (!parts[0].isBlank()) {
                    minPrice = new BigDecimal(parts[0].trim());
                }
                if (parts.length > 1 && !parts[1].isBlank()) {
                    maxPrice = new BigDecimal(parts[1].trim());
                }
            } catch (NumberFormatException ignored) {
                minPrice = null;
                maxPrice = null;
            }
        }

        Page<Product> products = productService.filterProducts(
                minPrice, maxPrice, categoryId, resolvedBrand, keyword, minRating, sortBy, safePage, safeSize
        );

        int totalPages = products.getTotalPages();
        List<Integer> pageNumbers = new ArrayList<>();
        if (totalPages > 0) {
            int start = Math.max(0, safePage - 2);
            int end = Math.min(totalPages - 1, safePage + 2);
            for (int i = start; i <= end; i++) {
                pageNumbers.add(i);
            }
        }

        model.addAttribute("products", products.getContent());
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("currentPage", safePage);
        model.addAttribute("pageNumbers", pageNumbers);
        model.addAttribute("brands", productService.getDistinctBrands());
        model.addAttribute("selectedCategory", selectedCategory);
        model.addAttribute("categoryBreadcrumb", categoryService.getBreadcrumb(categoryId));
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedBrand", resolvedBrand);
        model.addAttribute("minRating", minRating);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("categories", productService.getAllCategories());
        model.addAttribute("categoryTree", categoryService.getCategoryTree());

        return "product/list";
    }

    /** Legacy URL permanently redirects (301) to the canonical SEO URL {@code /p/{slug}-{id}}. */
    @GetMapping("/detailproduct/{id}")
    public ModelAndView detailProductInformation(@PathVariable Integer id) {
        ProductDetailView product = productService.getProductDetail(id);
        if (product == null) {
            ModelAndView notFound = new ModelAndView("error/404");
            notFound.setStatus(HttpStatus.NOT_FOUND);
            notFound.addObject("errorMessage", "Product not found with id: " + id);
            return notFound;
        }
        RedirectView redirect = new RedirectView(product.getCanonicalPath());
        redirect.setStatusCode(HttpStatus.MOVED_PERMANENTLY);
        return new ModelAndView(redirect);
    }

    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    @GetMapping("/import")
    public String importProduct(Model model) {
        List<Supplier> suppliers = supplierService.getAllSuppliers();
        List<Product> products = productService.getAllProducts();

        model.addAttribute("suppliers", suppliers);
        model.addAttribute("products", products);

        return "product/import_product";
    }
}
