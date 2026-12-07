package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.Status;

import java.math.BigDecimal;

/**
 * The fields staff may change on the product edit form (product/Edit_detail.html). Binding this instead of the
 * Product entity keeps request parameters away from fields such as soldCount, slug or version, and validates the
 * values before they reach the catalog.
 */
@Getter
@Setter
public class ProductUpdateForm {

    @NotBlank(message = "Tên sản phẩm không được để trống")
    @Size(max = 255, message = "Tên sản phẩm tối đa 255 ký tự")
    private String name;

    @NotBlank(message = "Mô tả không được để trống")
    private String description;

    @NotNull(message = "Giá bán không được để trống")
    @DecimalMin(value = "0.01", message = "Giá bán phải lớn hơn 0")
    private BigDecimal price;

    @NotNull(message = "Giá nhập không được để trống")
    @DecimalMin(value = "0", message = "Giá nhập không được âm")
    private BigDecimal importPrice;

    @Min(value = 0, message = "Giảm giá phải từ 0 đến 100%")
    @Max(value = 100, message = "Giảm giá phải từ 0 đến 100%")
    private int discount;

    @NotNull(message = "Số lượng không được để trống")
    @Min(value = 0, message = "Số lượng không được âm")
    private Integer quantity;

    @NotNull(message = "Vui lòng chọn trạng thái")
    private Status status;

    @Size(max = 255, message = "Hướng dẫn tối đa 255 ký tự")
    private String instruc;

    @Size(max = 255, message = "Tính năng tối đa 255 ký tự")
    private String feature;
}
