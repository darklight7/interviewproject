package com.example.notif.recipient;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.notif.support.AbstractApiTest;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RecipientApiTest extends AbstractApiTest {

    @Test
    void createsRecipientThenUpsertsOnSecondCall() throws Exception {
        var tenant = createTenant("recip");

        mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "externalId", "user-42",
                                "email", "user42@example.com",
                                "timezone", "Asia/Kolkata"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.externalId").value("user-42"))
                .andExpect(jsonPath("$.timezone").value("Asia/Kolkata"));

        // Same externalId again updates rather than conflicting, and returns 200 not 201.
        mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "externalId", "user-42",
                                "email", "moved@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("moved@example.com"));
    }

    @Test
    void sameExternalIdInTwoTenantsCreatesTwoDistinctRecipients() throws Exception {
        var tenantA = createTenant("shareda");
        var tenantB = createTenant("sharedb");

        String a = mockMvc.perform(authed(post("/api/v1/recipients"), tenantA.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "user-1", "email", "a@example.com"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String b = mockMvc.perform(authed(post("/api/v1/recipients"), tenantB.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "user-1", "email", "b@example.com"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(a).get("id").asString())
                .isNotEqualTo(objectMapper.readTree(b).get("id").asString());
    }

    @Test
    void tenantCannotReadAnotherTenantsRecipient() throws Exception {
        var tenantA = createTenant("privatea");
        var tenantB = createTenant("privateb");

        String created = mockMvc.perform(authed(post("/api/v1/recipients"), tenantA.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "secret-user", "email", "s@example.com"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String recipientId = objectMapper.readTree(created).get("id").asString();

        // 404, not 403: tenant B must not learn that this id exists.
        mockMvc.perform(getAuthed("/api/v1/recipients/" + recipientId, tenantB.apiKey()))
                .andExpect(status().isNotFound());

        mockMvc.perform(authed(patch("/api/v1/recipients/" + recipientId), tenantB.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "secret-user", "email", "hacked@example.com"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(authed(delete("/api/v1/recipients/" + recipientId), tenantB.apiKey()))
                .andExpect(status().isNotFound());

        // Tenant A's data is untouched.
        mockMvc.perform(getAuthed("/api/v1/recipients/" + recipientId, tenantA.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("s@example.com"));
    }

    @Test
    void invalidTimezoneIsRejected() throws Exception {
        var tenant = createTenant("badzone");

        mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "tz-user", "timezone", "Mars/Olympus"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("not a valid IANA zone")));
    }

    @Test
    void invalidEmailAndPhoneFailValidation() throws Exception {
        var tenant = createTenant("badcontact");

        mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "bad", "email", "not-an-email"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "bad2", "phone", "555-1234"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("phone"));
    }

    @Test
    void preferencesRoundTrip() throws Exception {
        var tenant = createTenant("prefs");

        String created = mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "pref-user", "email", "p@example.com"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String recipientId = objectMapper.readTree(created).get("id").asString();

        // No explicit preferences yet: absence means opted in.
        mockMvc.perform(getAuthed("/api/v1/recipients/" + recipientId + "/preferences", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(authed(put("/api/v1/recipients/" + recipientId + "/preferences"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("channel", "SMS", "optedOut", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channel").value("SMS"))
                .andExpect(jsonPath("$.optedOut").value(true));

        // Setting the same channel again updates in place rather than creating a second row.
        mockMvc.perform(authed(put("/api/v1/recipients/" + recipientId + "/preferences"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("channel", "SMS", "optedOut", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optedOut").value(false));

        mockMvc.perform(getAuthed("/api/v1/recipients/" + recipientId + "/preferences", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void listFiltersByExternalIdAndEmail() throws Exception {
        var tenant = createTenant("search");

        for (var entry : List.of(
                Map.of("externalId", "find-me", "email", "findme@example.com"),
                Map.of("externalId", "other-one", "email", "other@example.com"))) {
            mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(entry)))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(getAuthed("/api/v1/recipients?externalId=find-me", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].externalId").value("find-me"));

        mockMvc.perform(getAuthed("/api/v1/recipients?email=OTHER@example.com", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].externalId").value("other-one"));

        mockMvc.perform(getAuthed("/api/v1/recipients", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
    }

    @Test
    void deviceTokensPersistAsJson() throws Exception {
        var tenant = createTenant("tokens");

        mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "externalId", "push-user",
                                "deviceTokens", List.of("fcm:aaa", "apns:bbb")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deviceTokens.length()").value(2))
                .andExpect(jsonPath("$.deviceTokens[0]").value("fcm:aaa"));
    }

    @Test
    void unknownRecipientReturnsNotFound() throws Exception {
        var tenant = createTenant("missing");

        mockMvc.perform(getAuthed("/api/v1/recipients/" + UUID.randomUUID(), tenant.apiKey()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteRemovesRecipient() throws Exception {
        var tenant = createTenant("deletable");

        String created = mockMvc.perform(authed(post("/api/v1/recipients"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("externalId", "goodbye"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String recipientId = objectMapper.readTree(created).get("id").asString();

        mockMvc.perform(authed(delete("/api/v1/recipients/" + recipientId), tenant.apiKey()))
                .andExpect(status().isNoContent());

        mockMvc.perform(getAuthed("/api/v1/recipients/" + recipientId, tenant.apiKey()))
                .andExpect(status().isNotFound());
    }
}
