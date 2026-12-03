package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.ProductDTO;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.SupplierService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/suppliers")
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
public class SupplierRestController {

    @Autowired
    private SupplierService supplierService;

    // Lấy danh sách tất cả nhà cung cấp
    @GetMapping
    public List<Map<String, Object>> getAllSuppliers() {
        return supplierService.getAllSuppliers()
                .stream()
                .map(s -> {
                    Map<String, Object> supplier = new HashMap<>();
                    supplier.put("supplier_id", s.getSupplier_id());
                    supplier.put("name", s.getName());
                    return supplier;
                })
                .toList();
    }

    // Lấy sản phẩm theo nhà cung cấp
    @GetMapping("/{supplierId}/products")
    public ResponseEntity<List<ProductDTO>> getProductsBySupplier(
            @PathVariable Integer supplierId,
            @RequestParam(name = "category_id", required = false) Integer categoryId
    ) {
        return ResponseEntity.ok(supplierService.getProductsBySupplier(supplierId, categoryId));
    }

}
