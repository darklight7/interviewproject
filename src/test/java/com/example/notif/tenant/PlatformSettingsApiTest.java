package com.example.notif.tenant;

import java.util.Map;

import com.example.notif.support.AbstractApiTest;
import com.example.notif.tenant.dto.UpdatePlatformSettingsRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlatformSettingsApiTest extends AbstractApiTest {

    @Autowired
    private PlatformSettingsService platformSettingsService;

    /**
     * Platform settings are a single global row shared by every test in the suite, so this class must
     * put them back or it silently breaks unrelated tests that create tenants.
     */
    @AfterEach
    void restoreDefaults() {
        platformSettingsService.update(new UpdatePlatformSettingsRequest(5000, 100, 200));
    }

    @Test
    void globalLimitsCanBeRaisedAndAreThenAcceptedForTenants() throws Exception {
        String platformKey = platformApiKey();

        mockMvc.perform(authed(put("/api/v1/admin/settings"), platformKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("globalMaxRatePerSec", 9000))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.globalMaxRatePerSec").value(9000));

        mockMvc.perform(authed(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/v1/admin/tenants"), platformKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", "Fast",
                                "slug", "fast-" + Long.toHexString(System.nanoTime()),
                                "rateLimitPerSec", 8000))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tenant.rateLimitPerSec").value(8000));
    }

    @Test
    void defaultTenantRateAboveCeilingIsRejected() throws Exception {
        mockMvc.perform(authed(put("/api/v1/admin/settings"), platformApiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "globalMaxRatePerSec", 50,
                                "defaultTenantRatePerSec", 500))))
                .andExpect(status().isUnprocessableEntity());
    }
}
