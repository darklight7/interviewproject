package com.example.notif.notification;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.delivery.DeliveryRepository;
import com.example.notif.delivery.DeliveryState;
import com.example.notif.support.AbstractApiTest;
import com.example.notif.support.TenantFixture;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IdempotencyAndBatchApiTest extends AbstractApiTest {

    @Autowired
    private TenantFixture fixture;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Test
    void sameIdempotencyKeyAndBodyReturnsTheOriginalNotification() throws Exception {
        var tenant = createTenant("idem");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "once", Channel.SMS, null, "Hi {{x}}");

        String payload = json(Map.of(
                "recipientId", recipientId.toString(),
                "templateKey", "once",
                "channels", List.of("SMS"),
                "variables", Map.of("x", "1")));

        String first = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .header("Idempotency-Key", "order-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        // The replay is 200, not 202: nothing new was created.
        String second = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .header("Idempotency-Key", "order-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String firstId = objectMapper.readTree(first).get("id").asString();
        assertThat(objectMapper.readTree(second).get("id").asString()).isEqualTo(firstId);

        // Exactly one delivery exists, so the recipient is not messaged twice.
        assertThat(deliveryRepository.findByNotificationIdOrderByChannelAsc(UUID.fromString(firstId)))
                .hasSize(1);
    }

    @Test
    void variableOrderDoesNotChangeTheRequestHash() throws Exception {
        var tenant = createTenant("idemorder");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "ordered", Channel.SMS, null, "{{a}} {{b}}");

        String first = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .header("Idempotency-Key", "same-content")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"recipientId":"%s","templateKey":"ordered","channels":["SMS"],
                                 "variables":{"a":"1","b":"2"}}""".formatted(recipientId)))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        // Same content, different key order in the JSON: must still be recognised as a replay.
        mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .header("Idempotency-Key", "same-content")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"templateKey":"ordered","recipientId":"%s","channels":["SMS"],
                                 "variables":{"b":"2","a":"1"}}""".formatted(recipientId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(objectMapper.readTree(first).get("id").asString()));
    }

    @Test
    void reusingAnIdempotencyKeyWithADifferentBodyIsAConflict() throws Exception {
        var tenant = createTenant("idemconflict");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "conflicting", Channel.SMS, null, "Hi {{x}}");

        mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .header("Idempotency-Key", "reused")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "conflicting",
                                "channels", List.of("SMS"),
                                "variables", Map.of("x", "1")))))
                .andExpect(status().isAccepted());

        mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .header("Idempotency-Key", "reused")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "conflicting",
                                "channels", List.of("SMS"),
                                "variables", Map.of("x", "CHANGED")))))
                .andExpect(status().isConflict());
    }

    @Test
    void idempotencyKeysAreScopedPerTenant() throws Exception {
        var tenantA = createTenant("idema");
        var tenantB = createTenant("idemb");
        UUID recipientA = fixture.recipient(tenantA.id(), "user-1");
        UUID recipientB = fixture.recipient(tenantB.id(), "user-1");
        fixture.publishedTemplate(tenantA.id(), "shared", Channel.SMS, null, "Hi {{x}}");
        fixture.publishedTemplate(tenantB.id(), "shared", Channel.SMS, null, "Hi {{x}}");

        // The same key string used by two tenants must not collide.
        for (var pair : List.of(Map.entry(tenantA.apiKey(), recipientA),
                Map.entry(tenantB.apiKey(), recipientB))) {
            mockMvc.perform(authed(post("/api/v1/notifications"), pair.getKey())
                            .header("Idempotency-Key", "collision-test")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "recipientId", pair.getValue().toString(),
                                    "templateKey", "shared",
                                    "channels", List.of("SMS"),
                                    "variables", Map.of("x", "1")))))
                    .andExpect(status().isAccepted());
        }
    }

    @Test
    void requestWithoutIdempotencyKeyCreatesDistinctNotifications() throws Exception {
        var tenant = createTenant("nokey");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "repeatable", Channel.SMS, null, "Hi {{x}}");

        String payload = json(Map.of(
                "recipientId", recipientId.toString(),
                "templateKey", "repeatable",
                "channels", List.of("SMS"),
                "variables", Map.of("x", "1")));

        String first = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(first).get("id").asString())
                .isNotEqualTo(objectMapper.readTree(second).get("id").asString());
    }

    @Test
    void batchReportsPerItemOutcomesAndOneBadItemDoesNotRollBackTheRest() throws Exception {
        var tenant = createTenant("batch");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "bulk", Channel.SMS, null, "Hi {{name}}");

        Map<String, Object> good = Map.of(
                "recipientId", recipientId.toString(),
                "templateKey", "bulk",
                "channels", List.of("SMS"),
                "variables", Map.of("name", "Sid"));
        Map<String, Object> missingVariable = Map.of(
                "recipientId", recipientId.toString(),
                "templateKey", "bulk",
                "channels", List.of("SMS"),
                "variables", Map.of());
        Map<String, Object> unknownRecipient = Map.of(
                "recipientId", UUID.randomUUID().toString(),
                "templateKey", "bulk",
                "channels", List.of("SMS"),
                "variables", Map.of("name", "Sid"));

        mockMvc.perform(authed(post("/api/v1/notifications/batch"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("notifications",
                                List.of(good, missingVariable, good, unknownRecipient)))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.requested").value(4))
                .andExpect(jsonPath("$.accepted").value(2))
                .andExpect(jsonPath("$.rejected").value(2))
                .andExpect(jsonPath("$.results[0].accepted").value(true))
                .andExpect(jsonPath("$.results[1].accepted").value(false))
                .andExpect(jsonPath("$.results[1].missingVariables[0]").value("name"))
                .andExpect(jsonPath("$.results[2].accepted").value(true))
                .andExpect(jsonPath("$.results[3].accepted").value(false));

        // The two good items really did commit despite their failing siblings.
        mockMvc.perform(getAuthed("/api/v1/notifications", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
    }

    @Test
    void emptyBatchFailsValidation() throws Exception {
        var tenant = createTenant("emptybatch");

        mockMvc.perform(authed(post("/api/v1/notifications/batch"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("notifications", List.of()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelStopsQueuedDeliveriesAndReportsWhatCouldNotBeCancelled() throws Exception {
        var tenant = createTenant("cancel");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplateOnAllChannels(tenant.id(), "cancellable", "Body {{x}}");

        String body = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "cancellable",
                                "channels", List.of("EMAIL", "SMS"),
                                "variables", Map.of("x", "1"),
                                "scheduledAt", java.time.Instant.now().plusSeconds(3600).toString()))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        String notificationId = objectMapper.readTree(body).get("id").asString();

        mockMvc.perform(authed(post("/api/v1/notifications/" + notificationId + "/cancel"),
                        tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelled").value(2))
                .andExpect(jsonPath("$.notCancellable").value(0));

        assertThat(deliveryRepository.findByNotificationIdOrderByChannelAsc(UUID.fromString(notificationId)))
                .allSatisfy(d -> assertThat(d.getState()).isEqualTo(DeliveryState.CANCELLED));

        // Cancelling again is not an error, but nothing further is cancellable.
        mockMvc.perform(authed(post("/api/v1/notifications/" + notificationId + "/cancel"),
                        tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelled").value(0))
                .andExpect(jsonPath("$.notCancellable").value(2))
                .andExpect(jsonPath("$.results[0].reason").value("Already cancelled"));
    }

    @Test
    void suppressedDeliveriesAreNotCancellable() throws Exception {
        var tenant = createTenant("cancelsupp");
        fixture.publishedTemplateOnAllChannels(tenant.id(), "unreach", "Body {{x}}");
        UUID noAddress = fixture.recipientWithoutAddresses(tenant.id(), "ghost");

        String body = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", noAddress.toString(),
                                "templateKey", "unreach",
                                "channels", List.of("SMS"),
                                "variables", Map.of("x", "1")))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        String notificationId = objectMapper.readTree(body).get("id").asString();

        mockMvc.perform(authed(post("/api/v1/notifications/" + notificationId + "/cancel"),
                        tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelled").value(0))
                .andExpect(jsonPath("$.results[0].reason").value("Was never going to be sent"));
    }

    @Test
    void listFiltersByStatusChannelAndRecipient() throws Exception {
        var tenant = createTenant("filter");
        UUID one = fixture.recipient(tenant.id(), "user-1");
        UUID two = fixture.recipient(tenant.id(), "user-2");
        fixture.publishedTemplateOnAllChannels(tenant.id(), "filterable", "Body {{x}}");

        for (UUID recipient : List.of(one, two)) {
            mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "recipientId", recipient.toString(),
                                    "templateKey", "filterable",
                                    "channels", List.of("SMS"),
                                    "variables", Map.of("x", "1")))))
                    .andExpect(status().isAccepted());
        }

        mockMvc.perform(getAuthed("/api/v1/notifications?recipientId=" + one, tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(getAuthed("/api/v1/notifications?status=PENDING", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        mockMvc.perform(getAuthed("/api/v1/notifications?channel=SMS", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        mockMvc.perform(getAuthed("/api/v1/notifications?channel=PUSH", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }
}
