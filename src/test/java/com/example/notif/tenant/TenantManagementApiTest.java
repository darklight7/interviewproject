package com.example.notif.tenant;

import java.util.Map;

import com.example.notif.common.Channel;
import com.example.notif.support.AbstractApiTest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenantManagementApiTest extends AbstractApiTest {

    @Autowired
    private ChannelConfigRepository channelConfigRepository;

    @Test
    void createsTenantSeedsAllFourChannelsAndReturnsOneTimeKey() throws Exception {
        String platformKey = platformApiKey();
        String slug = "acme-" + Long.toHexString(System.nanoTime());

        String body = mockMvc.perform(authed(post("/api/v1/admin/tenants"), platformKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Acme", "slug", slug))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tenant.slug").value(slug))
                .andExpect(jsonPath("$.tenant.status").value("ACTIVE"))
                .andExpect(jsonPath("$.apiKey").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        var tenantId = java.util.UUID.fromString(objectMapper.readTree(body).get("tenant").get("id").asString());
        assertThat(channelConfigRepository.findByTenantIdOrderByChannel(tenantId))
                .extracting(ChannelConfig::getChannel)
                .containsExactlyInAnyOrder(Channel.values());
    }

    @Test
    void rateLimitAboveGlobalCeilingIsRejected() throws Exception {
        String platformKey = platformApiKey();

        int ceiling = mockMvc.perform(getAuthed("/api/v1/admin/settings", platformKey))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()
                .transform(s -> objectMapper.readTree(s).get("globalMaxRatePerSec").asInt());

        mockMvc.perform(authed(post("/api/v1/admin/tenants"), platformKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", "Too Fast",
                                "slug", "too-fast-" + Long.toHexString(System.nanoTime()),
                                "rateLimitPerSec", ceiling + 1))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Unprocessable Entity"));
    }

    @Test
    void duplicateSlugIsRejectedWithConflict() throws Exception {
        String platformKey = platformApiKey();
        var tenant = createTenant("dupe");

        mockMvc.perform(authed(post("/api/v1/admin/tenants"), platformKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Copy", "slug", tenant.slug()))))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidSlugFailsValidationWithFieldDetail() throws Exception {
        mockMvc.perform(authed(post("/api/v1/admin/tenants"), platformApiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Bad", "slug", "Not A Slug"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("slug"));
    }

    @Test
    void apiKeyPlaintextIsNeverReturnedAgain() throws Exception {
        String platformKey = platformApiKey();
        var tenant = createTenant("secretive");

        String listed = mockMvc.perform(
                        getAuthed("/api/v1/admin/tenants/" + tenant.id() + "/api-keys", platformKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].keyPrefix").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        assertThat(listed).doesNotContain(tenant.apiKey());
    }

    @Test
    void suspendingTenantImmediatelyDisablesItsKeys() throws Exception {
        String platformKey = platformApiKey();
        var tenant = createTenant("suspendable");

        mockMvc.perform(getAuthed("/api/v1/channels", tenant.apiKey()))
                .andExpect(status().isOk());

        mockMvc.perform(authed(patch("/api/v1/admin/tenants/" + tenant.id()), platformKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "SUSPENDED"))))
                .andExpect(status().isOk());

        mockMvc.perform(getAuthed("/api/v1/channels", tenant.apiKey()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void quietHoursRequireBothBounds() throws Exception {
        String platformKey = platformApiKey();
        var tenant = createTenant("quiet");

        mockMvc.perform(authed(patch("/api/v1/admin/tenants/" + tenant.id()), platformKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("quietHoursEnabled", true))))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(authed(patch("/api/v1/admin/tenants/" + tenant.id()), platformKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "quietHoursEnabled", true,
                                "quietHoursStart", "22:00:00",
                                "quietHoursEnd", "07:00:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quietHoursEnabled").value(true));
    }

    @Test
    void unknownTenantReturnsNotFound() throws Exception {
        mockMvc.perform(getAuthed("/api/v1/admin/tenants/" + java.util.UUID.randomUUID(),
                        platformApiKey()))
                .andExpect(status().isNotFound());
    }

    @Test
    void openApiAndHealthArePublic() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
