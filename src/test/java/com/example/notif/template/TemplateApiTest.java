package com.example.notif.template;

import java.util.List;
import java.util.Map;

import com.example.notif.common.Channel;
import com.example.notif.support.AbstractApiTest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TemplateApiTest extends AbstractApiTest {

    @Autowired
    private TemplateService templateService;

    private void createTemplate(String apiKey, String key, Channel channel, String locale,
                                String subject, String body) throws Exception {
        var payload = new java.util.LinkedHashMap<String, Object>();
        payload.put("key", key);
        payload.put("channel", channel.name());
        payload.put("body", body);
        if (locale != null) {
            payload.put("locale", locale);
        }
        if (subject != null) {
            payload.put("subject", subject);
        }

        mockMvc.perform(authed(post("/api/v1/templates"), apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isCreated());
    }

    private void publish(String apiKey, String key, Channel channel, String locale, int version)
            throws Exception {
        String url = "/api/v1/templates/%s/versions/%d/publish?channel=%s".formatted(key, version, channel);
        if (locale != null) {
            url += "&locale=" + locale;
        }
        mockMvc.perform(authed(post(url), apiKey)).andExpect(status().isOk());
    }

    @Test
    void createDerivesRequiredVarsFromThePlaceholders() throws Exception {
        var tenant = createTenant("tpl");

        mockMvc.perform(authed(post("/api/v1/templates"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "key", "welcome",
                                "channel", "EMAIL",
                                "subject", "Hi {{name}}",
                                "body", "Welcome to {{company}}!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version.version").value(1))
                .andExpect(jsonPath("$.version.status").value("DRAFT"))
                .andExpect(jsonPath("$.version.requiredVars",
                        org.hamcrest.Matchers.containsInAnyOrder("company", "name")));
    }

    @Test
    void declaringAVariableAbsentFromTheTemplateIsRejected() throws Exception {
        var tenant = createTenant("tpldecl");

        mockMvc.perform(authed(post("/api/v1/templates"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "key", "mismatch",
                                "channel", "SMS",
                                "body", "Hello {{name}}",
                                "requiredVars", List.of("name", "nonexistent")))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail",
                        org.hamcrest.Matchers.containsString("nonexistent")));
    }

    @Test
    void duplicateTemplateIdentityIsRejected() throws Exception {
        var tenant = createTenant("tpldupe");
        createTemplate(tenant.apiKey(), "dupe", Channel.SMS, "en-US", null, "Body {{x}}");

        mockMvc.perform(authed(post("/api/v1/templates"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "key", "dupe", "channel", "SMS", "locale", "en-US",
                                "body", "Other {{x}}"))))
                .andExpect(status().isConflict());
    }

    @Test
    void emailRequiresSubjectAndSmsForbidsIt() throws Exception {
        var tenant = createTenant("tplsubj");

        mockMvc.perform(authed(post("/api/v1/templates"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("key", "nosubj", "channel", "EMAIL", "body", "Body"))))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(authed(post("/api/v1/templates"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("key", "smssubj", "channel", "SMS",
                                "subject", "Nope", "body", "Body"))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void publishingArchivesThePreviousVersionAndBecomesCurrent() throws Exception {
        var tenant = createTenant("tplpub");
        createTemplate(tenant.apiKey(), "news", Channel.SMS, "en-US", null, "v1 {{x}}");
        publish(tenant.apiKey(), "news", Channel.SMS, "en-US", 1);

        mockMvc.perform(authed(post("/api/v1/templates/news/versions?channel=SMS&locale=en-US"),
                        tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("body", "v2 {{x}}"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version.version").value(2));

        publish(tenant.apiKey(), "news", Channel.SMS, "en-US", 2);

        mockMvc.perform(getAuthed("/api/v1/templates/news", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].currentVersion").value(2))
                .andExpect(jsonPath("$[0].versions[0].status").value("PUBLISHED"))
                .andExpect(jsonPath("$[0].versions[1].status").value("ARCHIVED"));
    }

    @Test
    void publishingAnAlreadyPublishedVersionIsAConflict() throws Exception {
        var tenant = createTenant("tplrepub");
        createTemplate(tenant.apiKey(), "once", Channel.SMS, "en-US", null, "body {{x}}");
        publish(tenant.apiKey(), "once", Channel.SMS, "en-US", 1);

        mockMvc.perform(authed(
                        post("/api/v1/templates/once/versions/1/publish?channel=SMS&locale=en-US"),
                        tenant.apiKey()))
                .andExpect(status().isConflict());
    }

    @Test
    void previewRendersWithoutSendingAndReportsUnusedVariables() throws Exception {
        var tenant = createTenant("tplprev");
        createTemplate(tenant.apiKey(), "greet", Channel.EMAIL, "en-US", "Hi {{name}}", "Bye {{name}}");
        publish(tenant.apiKey(), "greet", Channel.EMAIL, "en-US", 1);

        mockMvc.perform(authed(post("/api/v1/templates/greet/preview?channel=EMAIL&locale=en-US"),
                        tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("variables", Map.of("name", "Sid", "extra", "unused")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value("Hi Sid"))
                .andExpect(jsonPath("$.body").value("Bye Sid"))
                .andExpect(jsonPath("$.unusedVariables[0]").value("extra"));
    }

    @Test
    void previewWithMissingVariableReturns422ListingThem() throws Exception {
        var tenant = createTenant("tplmiss");
        createTemplate(tenant.apiKey(), "needy", Channel.SMS, "en-US", null, "{{alpha}} and {{beta}}");

        mockMvc.perform(authed(post("/api/v1/templates/needy/preview?channel=SMS&locale=en-US"),
                        tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("variables", Map.of("alpha", "1")))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.missingVariables[0]").value("beta"));
    }

    @Test
    void localeFallbackChainPrefersRecipientLocaleThenTenantDefault() throws Exception {
        var tenant = createTenant("tplloc");
        createTemplate(tenant.apiKey(), "multi", Channel.SMS, "en-US", null, "English {{x}}");
        createTemplate(tenant.apiKey(), "multi", Channel.SMS, "fr-FR", null, "Francais {{x}}");
        publish(tenant.apiKey(), "multi", Channel.SMS, "en-US", 1);
        publish(tenant.apiKey(), "multi", Channel.SMS, "fr-FR", 1);

        // Exact recipient locale wins.
        assertThat(templateService.resolveForSend(tenant.id(), "multi", Channel.SMS, "fr-FR", "en-US"))
                .get().extracting(r -> r.version().getBody()).isEqualTo("Francais {{x}}");

        // Unknown recipient locale falls back to the tenant default.
        assertThat(templateService.resolveForSend(tenant.id(), "multi", Channel.SMS, "de-DE", "en-US"))
                .get().extracting(r -> r.version().getBody()).isEqualTo("English {{x}}");

        // No locale information at all still resolves to some published version.
        assertThat(templateService.resolveForSend(tenant.id(), "multi", Channel.SMS, null, null))
                .isPresent();
    }

    @Test
    void unpublishedTemplateDoesNotResolveForSend() throws Exception {
        var tenant = createTenant("tpldraft");
        createTemplate(tenant.apiKey(), "draftonly", Channel.SMS, "en-US", null, "draft {{x}}");

        // A draft must never be sendable — that is the point of the publish step.
        assertThat(templateService.resolveForSend(tenant.id(), "draftonly", Channel.SMS, "en-US", "en-US"))
                .isEmpty();
    }

    @Test
    void tenantCannotReadOrDeleteAnotherTenantsTemplate() throws Exception {
        var tenantA = createTenant("tplowner");
        var tenantB = createTenant("tplother");
        createTemplate(tenantA.apiKey(), "confidential", Channel.SMS, "en-US", null, "secret {{x}}");

        mockMvc.perform(getAuthed("/api/v1/templates/confidential", tenantB.apiKey()))
                .andExpect(status().isNotFound());

        mockMvc.perform(authed(
                        delete("/api/v1/templates/confidential?channel=SMS&locale=en-US"),
                        tenantB.apiKey()))
                .andExpect(status().isNotFound());

        mockMvc.perform(getAuthed("/api/v1/templates/confidential", tenantA.apiKey()))
                .andExpect(status().isOk());

        // Listing is scoped too: B sees nothing of A's.
        mockMvc.perform(getAuthed("/api/v1/templates", tenantB.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void malformedPlaceholderIsRejectedAtAuthoringTime() throws Exception {
        var tenant = createTenant("tplbad");

        mockMvc.perform(authed(post("/api/v1/templates"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("key", "broken", "channel", "SMS",
                                "body", "Hello {{unclosed"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail",
                        org.hamcrest.Matchers.containsString("Unterminated")));
    }

    @Test
    void deleteRemovesTemplateAndItsVersions() throws Exception {
        var tenant = createTenant("tpldel");
        createTemplate(tenant.apiKey(), "temporary", Channel.SMS, "en-US", null, "bye {{x}}");
        publish(tenant.apiKey(), "temporary", Channel.SMS, "en-US", 1);

        mockMvc.perform(authed(delete("/api/v1/templates/temporary?channel=SMS&locale=en-US"),
                        tenant.apiKey()))
                .andExpect(status().isNoContent());

        mockMvc.perform(getAuthed("/api/v1/templates/temporary", tenant.apiKey()))
                .andExpect(status().isNotFound());
    }
}
