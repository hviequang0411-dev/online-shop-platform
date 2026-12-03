package spring.backend.m_bl5_g1_su25;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.ProvinceRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.WardRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.entity.Product;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.enums.Status;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Province;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Staff;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Ward;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.UserStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.CustomerRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.StaffRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.UserRepository;

import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    protected static final String SESSION_COOKIE = "SESSION";

    @ServiceConnection
    protected static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("smartshop_test")
            .withUsername("test")
            .withPassword("test");

    /** Sessions, caches and (outside the test profile) rate-limit buckets live here. */
    @ServiceConnection(name = "redis")
    protected static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    static {
        MYSQL.start();
        REDIS.start();
    }

    @MockitoBean
    protected JavaMailSender javaMailSender;

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected CustomerRepository customerRepository;

    @Autowired
    protected StaffRepository staffRepository;

    @Autowired
    protected ProductRepository productRepository;

    @Autowired
    protected ProvinceRepository provinceRepository;

    @Autowired
    protected WardRepository wardRepository;

    @Autowired
    protected TransactionTemplate transactionTemplate;

    /** Logs in through the real form login and returns the Spring Session cookie of the new session. */
    protected Cookie loginAndGetSessionCookie(String username, String rawPassword, String clientIp) throws Exception {
        MvcResult result = mockMvc.perform(post("/authority/signin")
                        .with(csrf())
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        })
                        .param("username", username)
                        .param("password", rawPassword))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Cookie sessionCookie = result.getResponse().getCookie(SESSION_COOKIE);
        assertNotNull(sessionCookie, "Login should issue a SESSION cookie");
        return sessionCookie;
    }

    protected User ensureUserOneExists() {
        return userRepository.findById(1).orElseGet(() -> createCustomerUser("userone", "Password@123"));
    }

    protected User createCustomerUser(String prefix, String rawPassword) {
        return transactionTemplate.execute(status -> {
            String suffix = uniqueSuffix();
            User user = User.builder()
                    .username(prefix + "_" + suffix)
                    .email(prefix + "_" + suffix + "@test.local")
                    .password(passwordEncoder.encode(rawPassword))
                    .role(Role.CUSTOMER)
                    .status(UserStatus.ACTIVE)
                    .isDeleted(false)
                    .phoneNumber("0901234567")
                    .build();
            User saved = userRepository.save(user);
            Customer customer = Customer.builder()
                    .user(saved)
                    .firstname("Customer")
                    .lastname(suffix)
                    .build();
            customerRepository.save(customer);
            return saved;
        });
    }

    protected User createStaffUser(String prefix, String rawPassword) {
        return transactionTemplate.execute(status -> {
            String suffix = uniqueSuffix();
            User user = User.builder()
                    .username(prefix + "_" + suffix)
                    .email(prefix + "_" + suffix + "@test.local")
                    .password(passwordEncoder.encode(rawPassword))
                    .role(Role.STAFF)
                    .status(UserStatus.ACTIVE)
                    .isDeleted(false)
                    .phoneNumber("0902234567")
                    .build();
            User saved = userRepository.save(user);
            Staff staff = Staff.builder()
                    .user(saved)
                    .firstname("Staff")
                    .lastname(suffix)
                    .build();
            staffRepository.save(staff);
            return saved;
        });
    }

    protected User createAdminUser(String prefix, String rawPassword) {
        return transactionTemplate.execute(status -> {
            String suffix = uniqueSuffix();
            User user = User.builder()
                    .username(prefix + "_" + suffix)
                    .email(prefix + "_" + suffix + "@test.local")
                    .password(passwordEncoder.encode(rawPassword))
                    .role(Role.ADMIN)
                    .status(UserStatus.ACTIVE)
                    .isDeleted(false)
                    .phoneNumber("0903234567")
                    .build();
            User saved = userRepository.save(user);
            Staff staff = Staff.builder()
                    .user(saved)
                    .firstname("Admin")
                    .lastname(suffix)
                    .build();
            staffRepository.save(staff);
            return saved;
        });
    }

    protected void ensureLocationData() {
        Province province = provinceRepository.findById("01").orElseGet(() -> {
            Province p = new Province();
            p.setProvince_code("01");
            p.setName("Thành phố Hà Nội");
            return provinceRepository.save(p);
        });

        if (wardRepository.findById("00001").isEmpty()) {
            Ward w = new Ward();
            w.setWard_code("00001");
            w.setName("Phường Phúc Xá");
            w.setProvinces(province);
            wardRepository.save(w);
        }
    }

    protected Product createProduct(String name, BigDecimal price, int quantity) {
        Product product = new Product();
        product.setName(name);
        product.setDescription("Test product description for " + name);
        product.setPrice(price);
        product.setImportPrice(price.multiply(new BigDecimal("0.70")));
        product.setSalePrice(price);
        product.setQuantity(quantity);
        product.setMinQuantity(1);
        product.setStatus(quantity > 0 ? Status.IN_STOCK : Status.OUT_STOCK);
        product.setBrand("AuraTest");
        product.setDiscount(0);
        return productRepository.save(product);
    }

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
