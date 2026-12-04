package com.findit.it;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ClaimLifecycleIT extends AbstractIntegrationTest {

    private record Scenario(String alice, String bob, long lostId, long foundId) {
    }

    /** Alice loses a phone, Bob finds a very similar one -> the system suggests a match. */
    private Scenario lostAndFoundMatched() throws Exception {
        String alice = studentToken("alice");
        String bob = studentToken("bob");
        long lostId = createItem(alice, itemBody("LOST", "Black iPhone 13", "black iphone cracked screen case",
                "Electronics", "Library"));
        long foundId = createItem(bob, itemBody("FOUND", "Black iPhone 13", "black iphone cracked screen case",
                "Electronics", "library"));
        return new Scenario(alice, bob, lostId, foundId);
    }

    private long submitClaim(String token, long itemId) throws Exception {
        String body = send(post("/api/claims"), token, Map.of("itemId", itemId, "proofDetail", "Lock screen is my dog"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    @Test
    void fullLifecycle_reportMatchClaimApproveReturn() throws Exception {
        Scenario s = lostAndFoundMatched();

        getWith("/api/matches/my", s.alice())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].score").value(greaterThanOrEqualTo(60)));
        getWith("/api/items/" + s.lostId(), s.alice()).andExpect(jsonPath("$.status").value("MATCHED"));
        getWith("/api/items/" + s.foundId(), s.bob()).andExpect(jsonPath("$.status").value("MATCHED"));
        getWith("/api/notifications", s.alice()).andExpect(jsonPath("$[0].type").value("MATCH_FOUND"));

        long claimId = submitClaim(s.alice(), s.foundId());
        getWith("/api/items/" + s.foundId(), s.bob()).andExpect(jsonPath("$.status").value("CLAIMED"));
        getWith("/api/notifications", s.bob()).andExpect(jsonPath("$[0].type").value("CLAIM_SUBMITTED"));

        String staff = securityToken();
        getWith("/api/claims/review", staff).andExpect(jsonPath("$.length()").value(1));
        send(put("/api/claims/review/" + claimId + "/approve"), staff, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        getWith("/api/items/" + s.foundId(), s.bob()).andExpect(jsonPath("$.status").value("VERIFIED"));
        getWith("/api/notifications", s.alice()).andExpect(jsonPath("$[0].type").value("CLAIM_APPROVED"));

        send(post("/api/claims/review/" + claimId + "/return"), staff, null).andExpect(status().isOk());
        getWith("/api/items/" + s.foundId(), s.bob()).andExpect(jsonPath("$.status").value("RETURNED"));
        getWith("/api/notifications", s.alice()).andExpect(jsonPath("$[0].type").value("ITEM_RETURNED"));

        JsonNode history = getJson("/api/items/" + s.foundId() + "/history", s.bob());
        org.junit.jupiter.api.Assertions.assertEquals(5, history.size());
        org.junit.jupiter.api.Assertions.assertEquals("RETURNED", history.get(4).get("toStatus").asText());
        getWith("/api/admin/stats", adminToken()).andExpect(jsonPath("$.itemsReturned").value(1));
    }

    @Test
    void securityStaffRejectsClaim_itemReturnsToMatched_andNoteIsRequired() throws Exception {
        Scenario s = lostAndFoundMatched();
        long claimId = submitClaim(s.alice(), s.foundId());
        String staff = securityToken();

        send(put("/api/claims/review/" + claimId + "/reject"), staff, Map.of("reviewNote", ""))
                .andExpect(status().isBadRequest());
        send(put("/api/claims/review/" + claimId + "/reject"), staff, Map.of("reviewNote", "Detail does not match"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        getWith("/api/items/" + s.foundId(), s.bob()).andExpect(jsonPath("$.status").value("MATCHED"));
        getWith("/api/notifications", s.alice())
                .andExpect(jsonPath("$[0].type").value("CLAIM_REJECTED"))
                .andExpect(jsonPath("$[0].message").value(org.hamcrest.Matchers.containsString("Detail does not match")));
    }

    @Test
    void invalidTransitions_return409() throws Exception {
        Scenario s = lostAndFoundMatched();
        long claimId = submitClaim(s.alice(), s.foundId());
        String staff = securityToken();

        send(post("/api/claims/review/" + claimId + "/return"), staff, null).andExpect(status().isConflict());
        send(put("/api/claims/review/" + claimId + "/approve"), staff, null).andExpect(status().isOk());
        send(put("/api/claims/review/" + claimId + "/approve"), staff, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        String carol = studentToken("carol");
        send(post("/api/claims"), carol, Map.of("itemId", s.foundId(), "proofDetail", "I own it too"))
                .andExpect(status().isConflict());
    }

    @Test
    void claimRules_ownItemForbidden_duplicateConflict_withdrawAllowed() throws Exception {
        String bob = studentToken("bob");
        String alice = studentToken("alice");
        long foundId = createItem(bob, itemBody("FOUND", "Green Umbrella", "Large green umbrella", "Other", "Gate"));

        send(post("/api/claims"), bob, Map.of("itemId", foundId, "proofDetail", "mine"))
                .andExpect(status().isForbidden());

        long claimId = submitClaim(alice, foundId);
        send(post("/api/claims"), alice, Map.of("itemId", foundId, "proofDetail", "again"))
                .andExpect(status().isConflict());

        send(delete("/api/claims/" + claimId), alice, null).andExpect(status().isNoContent());
        getWith("/api/items/" + foundId, bob).andExpect(jsonPath("$.status").value("REPORTED"));
    }
}
