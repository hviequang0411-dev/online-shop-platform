package spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.dto.response;

import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.*;
import lombok.experimental.FieldDefaults;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.Status;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

@FieldDefaults(level= AccessLevel.PRIVATE)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Data
public class ProductResponse implements Serializable {
    @Serial
    // Bumped whenever fields change, so entries cached by an older version are dropped instead of misread.
    private static final long serialVersionUID = 2L;

    Integer product_id;
    String name;
    String description;
    String imageUrl;

    /** Price the customer pays (Product#getEffectivePrice). */
    Double price;
    /** List price; shown struck through only when it is higher than {@link #price}. */
    Double listPrice;
    Integer quantity;
    Integer sales_count = 0;
    @Enumerated(EnumType.STRING)
    Status status;
    LocalDateTime created_at;
    LocalDateTime updated_at;

}
