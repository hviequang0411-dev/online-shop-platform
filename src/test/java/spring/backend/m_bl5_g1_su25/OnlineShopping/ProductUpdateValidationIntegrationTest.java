package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.junit.jupiter.api.Test;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductUpdateValidationIntegrationTest extends AbstractIntegrationTest {

    @Test
    void invalidValuesAreRejectedAndLeaveTheProductUnchanged() throws Exception {
        User staff = createStaffUser("product_validate", "Secret@123");
        Product product = createProduct("Validated Lamp", new BigDecimal("500000.00"), 7);
        Integer id = product.getProduct_id();

        // Discount above 100% would make the sale price negative; a negative quantity is not a stock level.
        mockMvc.perform(post("/product/update/" + id)
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("name", "Validated Lamp")
                        .param("description", "desc")
                        .param("price", "500000")
                        .param("importPrice", "300000")
                        .param("discount", "150")
                        .param("quantity", "-3")
                        .param("status", "IN_STOCK"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/product/detail/" + id))
                .andExpect(flash().attributeExists("error"));

        Product unchanged = productRepository.findById(id).orElseThrow();
        assertThat(unchanged.getQuantity()).isEqualTo(7);
        assertThat(unchanged.getDiscount()).isZero();
        assertThat(unchanged.getSalePrice()).isEqualByComparingTo("500000.00");
    }

    @Test
    void onlyFormFieldsAreBoundAndSalePriceFollowsTheDiscount() throws Exception {
        User staff = createStaffUser("product_bind", "Secret@123");
        Product product = createProduct("Bound Kettle", new BigDecimal("300000.00"), 4);
        Integer id = product.getProduct_id();

        mockMvc.perform(post("/product/update/" + id)
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("name", "Bound Kettle")
                        .param("description", "desc")
                        .param("price", "300000")
                        .param("importPrice", "200000")
                        .param("discount", "10")
                        .param("quantity", "4")
                        .param("status", "IN_STOCK")
                        // Not on the form: must not reach the entity.
                        .param("soldCount", "999")
                        .param("product_id", "99999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/product/detail/" + id));

        Product saved = productRepository.findById(id).orElseThrow();
        assertThat(saved.getSoldCount()).isZero();
        assertThat(saved.getSalePrice()).isEqualByComparingTo("270000.00");
    }

    @Test
    void updatingAMissingProductIsNotFound() throws Exception {
        User staff = createStaffUser("product_missing", "Secret@123");
        mockMvc.perform(post("/product/update/987654")
                        .with(user(CustomUserDetails.from(staff)))
                        .with(csrf())
                        .param("name", "Ghost")
                        .param("description", "desc")
                        .param("price", "1000")
                        .param("importPrice", "500")
                        .param("discount", "0")
                        .param("quantity", "1")
                        .param("status", "IN_STOCK"))
                .andExpect(status().isNotFound());
    }
}
