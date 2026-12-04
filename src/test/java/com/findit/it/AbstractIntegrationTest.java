package com.findit.it;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.findit.auth.TokenBlacklistRepository;
import com.findit.category.CategoryRepository;
import com.findit.claim.ClaimRepository;
import com.findit.item.ItemRepository;
import com.findit.item.ItemStatusHistoryRepository;
import com.findit.match.MatchSuggestionRepository;
import com.findit.notification.NotificationRepository;
import com.findit.user.UserRepository;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Base class of all integration tests: full Spring context, MockMvc, H2 (PostgreSQL mode) via the "test" profile.
 * Tokens always come from the real POST /api/auth/login endpoint.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    protected static final String ADMIN_EMAIL = "admin@test.local";
    protected static final String ADMIN_PASSWORD = "TestAdminPw#1";
    protected static final String SECURITY_EMAIL = "security@test.local";
    protected static final String SECURITY_PASSWORD = "TestSecurityPw#1";
    protected static final String STUDENT_PASSWORD = "StudentPw#123";

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ItemRepository itemRepository;
    @Autowired
    private ItemStatusHistoryRepository historyRepository;
    @Autowired
    private ClaimRepository claimRepository;
    @Autowired
    private MatchSuggestionRepository matchRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private TokenBlacklistRepository blacklistRepository;
    @Autowired
    private CategoryRepository categoryRepository;

    /** Removes everything a previous test created, but keeps the seeded roles, categories and accounts. */
    @BeforeEach
    void cleanDatabase() {
        notificationRepository.deleteAll();
        matchRepository.deleteAll();
        claimRepository.deleteAll();
        historyRepository.deleteAll();
        itemRepository.deleteAll();
        blacklistRepository.deleteAll();
        List<String> seeded = List.of(ADMIN_EMAIL, SECURITY_EMAIL);
        userRepository.findAll().stream()
                .filter(user -> !seeded.contains(user.getEmail()))
                .forEach(userRepository::delete);
        categoryRepository.findAll().stream()
                .filter(category -> category.getName().startsWith("ZZ-"))
                .forEach(categoryRepository::delete);
    }

    protected String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andReturn();
        if (result.getResponse().getStatus() != 200) {
            throw new IllegalStateException("Login failed with status " + result.getResponse().getStatus());
        }
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    protected String adminToken() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    protected String securityToken() throws Exception {
        return login(SECURITY_EMAIL, SECURITY_PASSWORD);
    }

    /** Registers a new student through the API and returns the e-mail address that was used. */
    protected String registerStudent(String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.local";
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Student " + prefix, "email", email, "password", STUDENT_PASSWORD))))
                .andReturn();
        return email;
    }

    protected String studentToken(String prefix) throws Exception {
        return login(registerStudent(prefix), STUDENT_PASSWORD);
    }

    protected long categoryId(String name) {
        return categoryRepository.findByNameIgnoreCase(name).orElseThrow().getId();
    }

    protected Map<String, Object> itemBody(String type, String title, String description, String category,
                                           String location) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", type);
        body.put("title", title);
        body.put("description", description);
        body.put("categoryId", categoryId(category));
        body.put("location", location);
        body.put("eventDate", LocalDate.now().toString());
        return body;
    }

    protected long createItem(String token, Map<String, Object> body) throws Exception {
        MvcResult result = send(post("/api/items"), token, body).andReturn();
        if (result.getResponse().getStatus() != 201) {
            throw new IllegalStateException("Item creation failed: " + result.getResponse().getContentAsString());
        }
        return json(result).get("id").asLong();
    }

    protected ResultActions send(MockHttpServletRequestBuilder builder, String token, Object body) throws Exception {
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(builder);
    }

    protected ResultActions getWith(String url, String token) throws Exception {
        return send(get(url), token, null);
    }

    protected JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    protected JsonNode getJson(String url, String token) throws Exception {
        return json(getWith(url, token).andReturn());
    }
}
