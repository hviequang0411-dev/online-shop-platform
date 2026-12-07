package spring.backend.m_bl5_g1_su25.OnlineShopping;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import spring.backend.m_bl5_g1_su25.AbstractIntegrationTest;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The dev/compose sample data (db/seed/R__seed_sample_data.sql) must apply on the current schema and every
 * product image it references must be served, so "docker compose up" shows 30 products with pictures.
 */
class SeedDataIntegrationTest extends AbstractIntegrationTest {

    private static final String SEED = "db/seed/R__seed_sample_data.sql";

    @Test
    void seedScriptAppliesOnCurrentSchemaInsideFreshDatabase() throws Exception {
        String baseJdbcUrl = MYSQL.getJdbcUrl().replace("/smartshop_test", "/");
        String seedDbUrl = MYSQL.getJdbcUrl().replace("/smartshop_test", "/seed_verify_test?createDatabaseIfNotExist=true");
        try {
            Flyway.configure()
                    .dataSource(seedDbUrl, "root", MYSQL.getPassword())
                    .locations("classpath:db/migration", "classpath:db/seed")
                    .load()
                    .migrate();
            try (Connection connection = DriverManager.getConnection(seedDbUrl, "root", MYSQL.getPassword());
                 Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM product WHERE image_url LIKE '/uploads/%'")) {
                rs.next();
                assertThat(rs.getInt(1)).isEqualTo(30);
            }
        } finally {
            try (Connection rootConn = DriverManager.getConnection(baseJdbcUrl, "root", MYSQL.getPassword());
                 Statement stmt = rootConn.createStatement()) {
                stmt.execute("DROP DATABASE IF EXISTS seed_verify_test");
            }
        }
    }

    @Test
    void seedDefinesThirtyProductsAndEveryImageIsServed() throws Exception {
        String sql = new ClassPathResource(SEED).getContentAsString(StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile("'(/uploads/[a-z0-9_]+\\.jpg)'").matcher(sql);
        Set<String> images = new LinkedHashSet<>();
        while (matcher.find()) {
            images.add(matcher.group(1));
        }

        assertThat(images).hasSize(30);
        for (String image : images) {
            mockMvc.perform(get(image)).andExpect(status().isOk());
        }
    }
}
