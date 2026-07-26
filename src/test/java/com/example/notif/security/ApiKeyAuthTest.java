package com.example.notif.security;

import java.util.Map;

import com.example.notif.support.AbstractApiTest;
import com.example.notif.tenant.ApiKeyRepository;
import com.example.notif.tenant.ApiKeyResponseIds;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Authentication and role enforcement. The cross-tenant cases here are the ones that matter most:
 * a leak between tenants is the worst failure this service can have.
 */
class ApiKeyAuthTest extends AbstractApiTest {

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Test
    void requestWithoutApiKeyIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/channels"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }

    @Test
    void unknownApiKeyIsUnauthorized() throws Exception {
        mockMvc.perform(getAuthed("/api/v1/channels", "ten_live_totally-made-up-key-value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void revokedApiKeyIsUnauthorized() throws Exception {
        var tenant = createTenant("revoked");
        String platformKey = platformApiKey();

        String keys = mockMvc.perform(
                        getAuthed("/api/v1/admin/tenants/" + tenant.id() + "/api-keys", platformKey))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String keyId = ApiKeyResponseIds.firstId(objectMapper, keys);

        mockMvc.perform(authed(delete("/api/v1/admin/tenants/" + tenant.id() + "/api-keys/" + keyId),
                        platformKey))
                .andExpect(status().isNoContent());

        mockMvc.perform(getAuthed("/api/v1/channels", tenant.apiKey()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tenantAdminCannotReachPlatformAdminEndpoints() throws Exception {
        var tenant = createTenant("nosy");

        mockMvc.perform(getAuthed("/api/v1/admin/tenants", tenant.apiKey()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));

        mockMvc.perform(getAuthed("/api/v1/admin/settings", tenant.apiKey()))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformAdminCannotUseTenantScopedEndpoints() throws Exception {
        // A platform key has no tenant, so tenant-scoped routes must reject it rather than
        // silently acting on an arbitrary tenant.
        mockMvc.perform(getAuthed("/api/v1/channels", platformApiKey()))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantCannotSeeOrModifyAnotherTenantsChannelConfig() throws Exception {
        var tenantA = createTenant("alpha");
        var tenantB = createTenant("beta");

        // Disable EMAIL for tenant B only.
        mockMvc.perform(authed(put("/api/v1/channels/EMAIL"), tenantB.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("enabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        // Tenant A's view is untouched: the path carries no tenant id, so A can only ever see its own.
        mockMvc.perform(getAuthed("/api/v1/channels/EMAIL", tenantA.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void tenantCannotRevokeAnotherTenantsApiKey() throws Exception {
        var tenantA = createTenant("owner");
        var tenantB = createTenant("thief");
        String platformKey = platformApiKey();

        String keys = mockMvc.perform(
                        getAuthed("/api/v1/admin/tenants/" + tenantA.id() + "/api-keys", platformKey))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String victimKeyId = ApiKeyResponseIds.firstId(objectMapper, keys);

        // Tenant B holds no platform role, so it cannot reach the admin route at all.
        mockMvc.perform(authed(
                        delete("/api/v1/admin/tenants/" + tenantA.id() + "/api-keys/" + victimKeyId),
                        tenantB.apiKey()))
                .andExpect(status().isForbidden());

        // And tenant A's key still works.
        mockMvc.perform(getAuthed("/api/v1/channels", tenantA.apiKey()))
                .andExpect(status().isOk());
    }

    @Test
    void revokingAKeyScopedToAnotherTenantReturnsNotFound() throws Exception {
        var tenantA = createTenant("keyowner");
        var tenantB = createTenant("keyborrower");
        String platformKey = platformApiKey();

        String keys = mockMvc.perform(
                        getAuthed("/api/v1/admin/tenants/" + tenantA.id() + "/api-keys", platformKey))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String tenantAKeyId = ApiKeyResponseIds.firstId(objectMapper, keys);

        // Right key id, wrong tenant in the path: 404, not 403 — we must not confirm the id exists.
        mockMvc.perform(authed(
                        delete("/api/v1/admin/tenants/" + tenantB.id() + "/api-keys/" + tenantAKeyId),
                        platformKey))
                .andExpect(status().isNotFound());
    }

    @Test
    void issuingAnAdditionalKeyForATenantWorksAndAuthenticates() throws Exception {
        var tenant = createTenant("multikey");
        String platformKey = platformApiKey();

        String created = mockMvc.perform(authed(
                        post("/api/v1/admin/tenants/" + tenant.id() + "/api-keys")
                                .queryParam("label", "CI pipeline key"), platformKey))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key.label").value("CI pipeline key"))
                .andReturn().getResponse().getContentAsString();

        String secondKey = objectMapper.readTree(created).get("apiKey").asString();

        mockMvc.perform(getAuthed("/api/v1/channels", secondKey))
                .andExpect(status().isOk());
    }

    @Test
    void lastUsedAtIsRecordedOnAuthentication() throws Exception {
        var tenant = createTenant("tracked");

        mockMvc.perform(getAuthed("/api/v1/channels", tenant.apiKey()))
                .andExpect(status().isOk());

        var keys = apiKeyRepository.findByTenantIdOrderByCreatedAtDesc(tenant.id());
        org.assertj.core.api.Assertions.assertThat(keys).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(keys.getFirst().getLastUsedAt()).isNotNull();
    }
}
