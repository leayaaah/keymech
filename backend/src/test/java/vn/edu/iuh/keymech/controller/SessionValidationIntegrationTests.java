package vn.edu.iuh.keymech.controller;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;
import vn.edu.iuh.keymech.model.User;
import vn.edu.iuh.keymech.model.enums.Role;
import vn.edu.iuh.keymech.repository.UserRepository;

@SpringBootTest
@Transactional
class SessionValidationIntegrationTests {

    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired ObjectMapper json;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    @DisplayName("TC-G01-VALIDATION: lọc giá và từ khóa, phân trang cố định 12")
    void catalogValidatesFiltersAndKeepsPageSize() throws Exception {
        mvc.perform(get("/api/products").param("minPrice", "-1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.message").value("Giá tối thiểu không được âm"));
        mvc.perform(get("/api/products").param("keyword", "a".repeat(101)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/products").param("minPrice", "2").param("maxPrice", "1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.message").value("Giá tối thiểu không được lớn hơn giá tối đa"));
        mvc.perform(get("/api/products").param("minPrice", "0").param("maxPrice", "0")
                .param("keyword", "a".repeat(100)).param("size", "99"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.size").value(12));
    }

    @Test
    @DisplayName("TC-PROFILE-VALIDATION: giới hạn theo schema, giữ trường không gửi")
    void profileRejectsOversizedFieldsAndAllowsPartialUpdate() throws Exception {
        MockHttpSession session = new MockHttpSession();
        User customer = createUser(Role.CUSTOMER);
        login(session, issueToken(session), customer);
        String token = issueToken(session);
        Map<String, String> oversized = Map.of(
            "fullName", "a".repeat(101),
            "email", "a".repeat(60) + "@" + "b".repeat(60) + "." + "c".repeat(27) + ".test",
            "phone", "0".repeat(16),
            "address", "a".repeat(256)
        );
        for (var field : oversized.entrySet()) {
            mvc.perform(put("/api/users/me").session(session).header("X-CSRF-TOKEN", token)
                    .contentType("application/json")
                    .content(json.writeValueAsString(Map.of(field.getKey(), field.getValue()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        }
        mvc.perform(put("/api/users/me").session(session).header("X-CSRF-TOKEN", token)
                .contentType("application/json").content("{\"address\":\"Địa chỉ mới\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.address").value("Địa chỉ mới"))
            .andExpect(jsonPath("$.fullName").value("CSRF Test"))
            .andExpect(jsonPath("$.email").value(customer.getEmail()))
            .andExpect(jsonPath("$.phone").value("0900000000"));
    }

    @Test
    @DisplayName("TC-CSRF-SESSION: yêu cầu token đúng phiên và làm mới sau đăng nhập, đăng xuất")
    void tokenFollowsSessionAndDoesNotReplaceRoleChecks() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String guestToken = issueToken(session);
        User admin = createUser(Role.ADMIN);

        mvc.perform(post("/api/auth/login").session(session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("CSRF_INVALID"));
        mvc.perform(post("/api/auth/login").session(session)
                .header("X-CSRF-TOKEN", issueToken(new MockHttpSession())))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("CSRF_INVALID"));
        login(session, guestToken, admin);

        mvc.perform(post("/api/auth/logout").session(session).header("X-CSRF-TOKEN", guestToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("CSRF_INVALID"));
        String adminToken = issueToken(session);
        mvc.perform(post("/api/cart/items").session(session).header("X-CSRF-TOKEN", adminToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("FORBIDDEN"));
        mvc.perform(post("/api/admin/categories").session(session).header("X-CSRF-TOKEN", adminToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of(
                    "name", "Danh mục CSRF", "slug", "csrf-" + UUID.randomUUID()))))
            .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/logout").session(session).header("X-CSRF-TOKEN", adminToken))
            .andExpect(status().isOk());
        MockHttpSession newSession = new MockHttpSession();
        mvc.perform(post("/api/auth/login").session(newSession).header("X-CSRF-TOKEN", adminToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("CSRF_INVALID"));
        login(newSession, issueToken(newSession), admin);
    }

    private String issueToken(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/csrf").session(session))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
            .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private User createUser(Role role) {
        User user = new User();
        user.setEmail(UUID.randomUUID() + "@example.test");
        user.setFullName("CSRF Test");
        user.setPhone("0900000000");
        user.setPassword(passwordEncoder.encode("local-test-password"));
        user.setRole(role);
        return users.save(user);
    }

    private void login(MockHttpSession session, String token, User user) throws Exception {
        mvc.perform(post("/api/auth/login").session(session).header("X-CSRF-TOKEN", token)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of(
                    "email", user.getEmail(), "password", "local-test-password"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value(user.getRole().name()));
    }
}
