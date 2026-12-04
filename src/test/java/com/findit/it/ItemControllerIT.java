package com.findit.it;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ItemControllerIT extends AbstractIntegrationTest {

    @Test
    void createItem_returns201WithLocationHeader() throws Exception {
        String token = studentToken("alice");

        send(post("/api/items"), token,
                itemBody("LOST", "Blue Backpack", "Blue backpack with a laptop sleeve", "Bags", "Cafeteria"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/items/")))
                .andExpect(jsonPath("$.status").value("REPORTED"))
                .andExpect(jsonPath("$.categoryName").value("Bags"));
    }

    @Test
    void createItem_withInvalidBody_returns400WithFieldErrors() throws Exception {
        String token = studentToken("alice");

        send(post("/api/items"), token, Map.of("type", "LOST", "title", "", "description", "x",
                "location", "Lab", "eventDate", LocalDate.now().plusDays(3).toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.categoryId").exists())
                .andExpect(jsonPath("$.fieldErrors.eventDate").exists());
    }

    @Test
    void studentCannotEditOrDeleteAnotherStudentsItem() throws Exception {
        String alice = studentToken("alice");
        String bob = studentToken("bob");
        long id = createItem(alice, itemBody("LOST", "Keys", "Keys with a blue tag", "Keys", "Gym"));

        send(put("/api/items/" + id), bob, itemBody("LOST", "Hijacked", "x", "Keys", "Gym"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        send(delete("/api/items/" + id), bob, null).andExpect(status().isForbidden());
        send(put("/api/items/" + id), alice, itemBody("LOST", "Keys (updated)", "Keys with a blue tag", "Keys", "Gym"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Keys (updated)"));
    }

    @Test
    void search_appliesCategoryLocationTypeStatusAndDateFilters_andHidesSensitiveFields() throws Exception {
        String alice = studentToken("alice");
        String bob = studentToken("bob");
        createItem(alice, itemBody("LOST", "Calculus Book", "Thick calculus textbook", "Books", "Main Library"));
        createItem(alice, itemBody("LOST", "Blue Scarf", "Wool scarf", "Clothing", "Cafeteria"));
        createItem(alice, itemBody("FOUND", "Silver Key", "Single silver key", "Keys", "Main Library"));

        getWith("/api/items", bob).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        getWith("/api/items?category=books", bob).andExpect(jsonPath("$.totalElements").value(1));
        getWith("/api/items?location=LIBRARY", bob).andExpect(jsonPath("$.totalElements").value(2));
        getWith("/api/items?type=FOUND", bob).andExpect(jsonPath("$.totalElements").value(1));
        getWith("/api/items?status=CLAIMED", bob).andExpect(jsonPath("$.totalElements").value(0));
        getWith("/api/items?fromDate=" + LocalDate.now().plusDays(1), bob)
                .andExpect(jsonPath("$.totalElements").value(0));
        getWith("/api/items?toDate=" + LocalDate.now() + "&size=2", bob)
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3));

        getWith("/api/items?category=Books", bob)
                .andExpect(jsonPath("$.content[0].description").value(nullValue()))
                .andExpect(jsonPath("$.content[0].ownerId").value(nullValue()));
        getWith("/api/items?category=Books", alice)
                .andExpect(jsonPath("$.content[0].description").value("Thick calculus textbook"));
    }

    @Test
    void securityStaff_seesOnlyFoundItemsInSearch() throws Exception {
        String alice = studentToken("alice");
        createItem(alice, itemBody("LOST", "Blue Scarf", "Wool scarf", "Clothing", "Cafeteria"));
        createItem(alice, itemBody("FOUND", "Silver Key", "Single silver key", "Keys", "Gym"));

        getWith("/api/items", securityToken())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("FOUND"))
                .andExpect(jsonPath("$.content[0].description").value("Single silver key"));
    }

    @Test
    void unknownItem_returns404InStandardErrorFormat() throws Exception {
        String token = studentToken("alice");

        getWith("/api/items/999999", token)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value(containsString("999999")))
                .andExpect(jsonPath("$.path").value("/api/items/999999"));
    }

    @Test
    void ownerAndAdminCanDelete_andDeleteReturns204() throws Exception {
        String alice = studentToken("alice");
        long first = createItem(alice, itemBody("LOST", "Pen", "Black pen", "Other", "Hall"));
        long second = createItem(alice, itemBody("LOST", "Mug", "White mug", "Other", "Hall"));

        send(delete("/api/items/" + first), alice, null).andExpect(status().isNoContent());
        send(delete("/api/items/" + second), adminToken(), null).andExpect(status().isNoContent());
        getWith("/api/items/" + first, alice).andExpect(status().isNotFound());
    }
}
