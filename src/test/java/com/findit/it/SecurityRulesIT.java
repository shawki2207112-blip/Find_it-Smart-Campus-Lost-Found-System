package com.findit.it;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

class SecurityRulesIT extends AbstractIntegrationTest {

    @Test
    void studentOnAdminEndpoint_returns403InStandardErrorFormat() throws Exception {
        String token = studentToken("alice");

        getWith("/api/admin/stats", token)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value("/api/admin/stats"));
    }

    @Test
    void studentOnClaimReview_returns403() throws Exception {
        String token = studentToken("alice");

        getWith("/api/claims/review", token).andExpect(status().isForbidden());
    }

    @Test
    void securityStaffOnAdminEndpoint_returns403() throws Exception {
        getWith("/api/admin/users", securityToken()).andExpect(status().isForbidden());
    }

    @Test
    void publicEndpointsAreReachableWithoutToken() throws Exception {
        getWith("/actuator/health", null).andExpect(status().isOk());
        getWith("/v3/api-docs", null).andExpect(status().isOk());
        getWith("/api/public/items/recent", null).andExpect(status().isOk());
        getWith("/index.html", null).andExpect(status().isOk());
    }
}
