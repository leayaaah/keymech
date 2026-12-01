package vn.edu.iuh.keymech.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import vn.edu.iuh.keymech.ai.AiChatbotService;
import vn.edu.iuh.keymech.model.User;
import vn.edu.iuh.keymech.model.enums.Role;
import vn.edu.iuh.keymech.repository.RecommendationRepository;
import vn.edu.iuh.keymech.repository.UserRepository;
import vn.edu.iuh.keymech.security.AppUserDetails;

@SpringBootTest(properties = {"app.chatbot.mode=rule", "app.recommendations.index-enabled=false"})
@ActiveProfiles("dev")
@Transactional
class RecommendationIntegrationTests {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired RecommendationRepository repository;
    @Autowired UserRepository users;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void publicEndpointsRespectLimitsAndDevExplanation() throws Exception {
        for (String path : List.of("/api/products/featured", "/api/products/1/related")) {
            mvc.perform(get(path).param("limit", "1").param("explain", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.products.length()").value(1))
                .andExpect(jsonPath("$.explanation[0].total").isNumber());
            for (String role : List.of("CUSTOMER", "STAFF", "ADMIN")) {
                mvc.perform(get(path).with(user("viewer").roles(role)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.explanation").doesNotExist());
            }
            mvc.perform(get(path).param("limit", "0")).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/products/9999999/related")).andExpect(status().isNotFound());
    }

    @Test
    void selectsStoredVectorsWithoutAiAndRechecksVisibility() throws Exception {
        assertThat(context.getBeansOfType(AiChatbotService.class)).isEmpty();
        jdbc.update("DELETE FROM vector_store WHERE JSON_VALUE(metadata, '$.type') = 'PRODUCT'");
        vector(8, true);
        vector(2, true);
        vector(7, true);
        vector(6, false);
        jdbc.update("UPDATE products SET status='HIDDEN' WHERE id=7");
        mvc.perform(get("/api/products/8/related").param("limit", "1").param("explain", "true"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.products[0].id").value(2))
            .andExpect(jsonPath("$.explanation[0].cosine").value(1.0));
    }

    @Test
    void popularityCountsOnlyRecentCompletedOrdersAndOrdersBeforeViews() throws Exception {
        long userId = jdbc.queryForObject("SELECT MIN(id) FROM users", Long.class);
        order(userId, 7, "COMPLETED", 0);
        order(userId, 1, "CONFIRMED", 0);
        order(userId, 2, "SHIPPING", 0);
        order(userId, 3, "CANCELLED", 0);
        order(userId, 4, "COMPLETED", 31);
        jdbc.update("""
            INSERT INTO user_activity(visitor_id, event_type, product_id, created_at)
            VALUES (?, 'VIEW_PRODUCT', 5, NOW()), (?, 'ADD_TO_CART', 6, NOW())
            """, UUID.randomUUID().toString(), UUID.randomUUID().toString());
        repository.refreshPopularity();
        assertThat(repository.popularity()).containsEntry(7L, 10.0).containsEntry(6L, 3.0)
            .containsEntry(5L, 1.0).doesNotContainKeys(1L, 2L, 3L, 4L);
        mvc.perform(get("/api/products/featured").param("limit", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.products[0].id").value(7));
    }

    @Test
    void personalizesOnlyTheCustomerWithHistory() throws Exception {
        jdbc.update("DELETE FROM product_stats");
        jdbc.update("DELETE FROM vector_store WHERE JSON_VALUE(metadata, '$.type') = 'PRODUCT'");
        vector(27, true);
        vector(28, false);
        var customer = customer();
        view(UUID.randomUUID().toString(), customer.getId(), 27, 0);

        var featured = get("/api/products/featured").param("limit", "1").param("explain", "true");
        mvc.perform(featured).andExpect(status().isOk())
            .andExpect(jsonPath("$.explanation[0].personalization").value(0.0));
        mvc.perform(featured.with(user(new AppUserDetails(customer))))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store, private"))
            .andExpect(jsonPath("$.products[0].id").value(27))
            .andExpect(jsonPath("$.explanation[0].personalization").value(0.30));
        mvc.perform(get("/api/products/featured").param("limit", "1").param("explain", "true")
                .with(user(new AppUserDetails(customer()))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.explanation[0].personalization").value(0.0));
    }

    @Test
    void affinitiesCountSameSessionViewsAndCompletedOrderPairs() throws Exception {
        var customer = customer();
        String visitorId = UUID.randomUUID().toString();
        view(visitorId, customer.getId(), 2, 0);
        view(visitorId, customer.getId(), 7, 15);
        view(visitorId, customer.getId(), 8, 90);
        String completed = order(customer.getId(), 2, "COMPLETED", 0);
        addItem(completed, 7);
        String unfinished = order(customer.getId(), 2, "SHIPPING", 0);
        addItem(unfinished, 8);

        repository.refreshAffinities();
        assertThat(repository.affinities(2)).containsEntry(7L, new RecommendationRepository.Affinity(1, 1))
            .doesNotContainKey(8L);
        assertThat(repository.affinities(7)).containsEntry(2L, new RecommendationRepository.Affinity(1, 1));
    }

    private User customer() {
        var customer = new User();
        customer.setFullName("Recommendation test");
        customer.setEmail(UUID.randomUUID() + "@example.test");
        customer.setPassword("test-only");
        customer.setRole(Role.CUSTOMER);
        return users.saveAndFlush(customer);
    }

    private void view(String visitorId, long userId, long productId, int minutesAgo) {
        jdbc.update("""
            INSERT INTO user_activity(visitor_id, user_id, event_type, product_id, created_at)
            VALUES (?, ?, 'VIEW_PRODUCT', ?, DATE_SUB(NOW(), INTERVAL ? MINUTE))
            """, visitorId, userId, productId, minutesAgo);
    }

    private void vector(long productId, boolean firstAxis) {
        String embedding = (firstAxis ? "[1,0" : "[0,1") + ",0".repeat(766) + "]";
        jdbc.update("""
            INSERT INTO vector_store(id, content, metadata, embedding)
            VALUES (UUID(), ?, JSON_OBJECT('type', 'PRODUCT', 'productId', ?), VEC_FromText(?))
            """, "Test product", productId, embedding);
    }

    private String order(long userId, long productId, String status, int ageDays) {
        String code = "TEST-" + UUID.randomUUID().toString().substring(0, 18);
        jdbc.update("""
            INSERT INTO orders(order_code, user_id, receiver_name, receiver_phone, shipping_address,
                payment_method, payment_status, status, total_amount, order_date)
            VALUES (?, ?, 'Test', '0000000000', 'Test', 'COD', ?, ?, 100,
                DATE_SUB(NOW(), INTERVAL ? DAY))
            """, code, userId, "COMPLETED".equals(status) ? "PAID" : "UNPAID", status, ageDays);
        addItem(code, productId);
        return code;
    }

    private void addItem(String code, long productId) {
        jdbc.update("""
            INSERT INTO order_items(order_id, product_id, quantity, unit_price)
            SELECT id, ?, 1, 100 FROM orders WHERE order_code = ?
            """, productId, code);
    }
}
