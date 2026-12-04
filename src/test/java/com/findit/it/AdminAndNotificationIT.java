package com.findit.it;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AdminAndNotificationIT extends AbstractIntegrationTest {

    @Test
    void adminStats_returnsCorrectCounts() throws Exception {
        String alice = studentToken("alice");
        createItem(alice, itemBody("LOST", "Phone A", "phone", "Electronics", "Lab"));
        createItem(alice, itemBody("LOST", "Laptop B", "laptop", "Electronics", "Hall"));
        createItem(alice, itemBody("LOST", "Novel C", "novel", "Books", "Cafe"));

        getWith("/api/admin/stats", adminToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemsReturned").value(0))
                .andExpect(jsonPath("$.unresolvedItems").value(3))
                .andExpect(jsonPath("$.totalUsers").value(3))
                .andExpect(jsonPath("$.itemsByStatus.REPORTED").value(3))
                .andExpect(jsonPath("$.mostCommonLostCategories[0].category").value("Electronics"))
                .andExpect(jsonPath("$.mostCommonLostCategories[0].count").value(2))
                .andExpect(jsonPath("$.mostCommonLostCategories[1].category").value("Books"));
    }

    @Test
    void admin_canChangeRolesAndDisableUsers() throws Exception {
        String email = registerStudent("target");
        String admin = adminToken();
        JsonNode users = getJson("/api/admin/users", admin);
        long targetId = 0;
        for (JsonNode user : users) {
            if (email.equals(user.get("email").asText())) {
                targetId = user.get("id").asLong();
            }
        }

        send(put("/api/admin/users/" + targetId + "/roles"), admin, Map.of("roles", List.of("ROLE_SECURITY_STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("ROLE_SECURITY_STAFF"));
        send(put("/api/admin/users/" + targetId + "/enabled"), admin, Map.of("enabled", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        send(post("/api/auth/login"), null, Map.of("email", email, "password", STUDENT_PASSWORD))
                .andExpect(status().isUnauthorized());
        send(delete("/api/admin/users/" + targetId), admin, null).andExpect(status().isNoContent());
        getWith("/api/admin/users/" + targetId, admin).andExpect(status().isNotFound());
    }

    @Test
    void notifications_canBeListedMarkedReadAndDeletedOnlyByTheirOwner() throws Exception {
        String alice = studentToken("alice");
        String bob = studentToken("bob");
        createItem(alice, itemBody("LOST", "Red Wallet", "red leather wallet", "Accessories", "Gym"));
        createItem(bob, itemBody("FOUND", "Red Wallet", "red leather wallet", "Accessories", "Gym"));

        JsonNode list = getJson("/api/notifications", alice);
        long id = list.get(0).get("id").asLong();

        send(put("/api/notifications/" + id + "/read"), bob, null).andExpect(status().isForbidden());
        send(put("/api/notifications/" + id + "/read"), alice, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));
        send(delete("/api/notifications/" + id), alice, null).andExpect(status().isNoContent());
        getWith("/api/notifications", alice).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void categories_adminWritesStudentsReadOnly_duplicateIs409() throws Exception {
        String admin = adminToken();
        String student = studentToken("alice");

        getWith("/api/categories", student).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(8));
        send(post("/api/categories"), student, Map.of("name", "ZZ-Test")).andExpect(status().isForbidden());
        String created = send(post("/api/categories"), admin, Map.of("name", "ZZ-Test"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        send(post("/api/categories"), admin, Map.of("name", "zz-test")).andExpect(status().isConflict());
        long id = objectMapper.readTree(created).get("id").asLong();
        send(delete("/api/categories/" + id), admin, null).andExpect(status().isNoContent());
    }
}
