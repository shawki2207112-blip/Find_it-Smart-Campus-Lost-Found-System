package com.findit.it;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthControllerIT extends AbstractIntegrationTest {

    @Test
    void registerLoginLogoutFlow_blacklistsTokenAfterLogout() throws Exception {
        String email = "flow@test.local";

        send(post("/api/auth/register"), null,
                Map.of("fullName", "Flow User", "email", email, "password", STUDENT_PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_STUDENT"))
                .andExpect(content -> org.junit.jupiter.api.Assertions.assertFalse(
                        content.getResponse().getContentAsString().toLowerCase().contains("password")));

        String token = login(email, STUDENT_PASSWORD);

        getWith("/api/auth/me", token).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        send(post("/api/auth/logout"), token, null).andExpect(status().isNoContent());
        getWith("/api/auth/me", token).andExpect(status().isUnauthorized());
    }

    @Test
    void requestWithoutToken_returns401InStandardErrorFormat() throws Exception {
        getWith("/api/items", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/api/items"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void register_withInvalidData_returns400WithFieldErrors() throws Exception {
        send(post("/api/auth/register"), null,
                Map.of("fullName", "", "email", "not-an-email", "password", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.fullName").exists());
    }

    @Test
    void register_duplicateEmail_returns409() throws Exception {
        String email = registerStudent("dup");

        send(post("/api/auth/register"), null,
                Map.of("fullName", "Dup Again", "email", email, "password", STUDENT_PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("already registered")));
    }

    @Test
    void login_withWrongPassword_returns401AndNoToken() throws Exception {
        String email = registerStudent("wrongpw");

        send(post("/api/auth/login"), null, Map.of("email", email, "password", "totally-wrong"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void register_alwaysCreatesStudent_evenIfRoleIsSupplied() throws Exception {
        send(post("/api/auth/register"), null,
                Map.of("fullName", "Sneaky", "email", "sneaky@test.local", "password", STUDENT_PASSWORD,
                        "roles", java.util.List.of("ROLE_ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles.length()").value(1))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_STUDENT"))
                .andExpect(jsonPath("$.roles[0]").value(not("ROLE_ADMIN")));
    }
}
