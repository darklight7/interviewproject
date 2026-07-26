package com.example.notif.notification;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.delivery.DeliveryRepository;
import com.example.notif.delivery.DeliveryState;
import com.example.notif.recipient.RecipientService;
import com.example.notif.support.AbstractApiTest;
import com.example.notif.support.TenantFixture;
import com.example.notif.tenant.TenantService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SendNotificationApiTest extends AbstractApiTest {

    @Autowired
    private TenantFixture fixture;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private RecipientService recipientService;

    @Autowired
    private TenantService tenantServiceBean;

    @Test
    void fansOutOneDeliveryPerChannelWithRenderedContentSnapshotted() throws Exception {
        var tenant = createTenant("send");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplateOnAllChannels(tenant.id(), "welcome", "Hello {{name}}");

        String body = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "welcome",
                                "channels", List.of("EMAIL", "SMS", "PUSH", "IN_APP"),
                                "variables", Map.of("name", "Sid")))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.deliveries.length()").value(4))
                .andReturn().getResponse().getContentAsString();

        UUID notificationId = UUID.fromString(objectMapper.readTree(body).get("id").asString());
        var deliveries = deliveryRepository.findByNotificationIdOrderByChannelAsc(notificationId);

        assertThat(deliveries).allSatisfy(d -> {
            assertThat(d.getState()).isEqualTo(DeliveryState.PENDING);
            // Content is rendered and snapshotted at enqueue, not left for the dispatcher.
            assertThat(d.getRenderedBody()).isEqualTo("Hello Sid");
            assertThat(d.getTemplateVersionId()).isNotNull();
            assertThat(d.getNextAttemptAt()).isNotNull();
            // The dedupe key is what stops a retry after an ambiguous timeout delivering twice.
            assertThat(d.getDedupeKey()).isEqualTo(d.getId().toString());
        });
    }

    @Test
    void duplicateChannelsAreCollapsed() throws Exception {
        var tenant = createTenant("dupchan");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "note", Channel.SMS, null, "Hi {{name}}");

        mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "note",
                                "channels", List.of("SMS", "SMS", "SMS"),
                                "variables", Map.of("name", "Sid")))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.deliveries.length()").value(1));
    }

    @Test
    void missingVariableRejectsTheWholeRequestAndPersistsNothing() throws Exception {
        var tenant = createTenant("missingvar");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "needy", Channel.SMS, null, "{{alpha}} {{beta}}");

        mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "needy",
                                "channels", List.of("SMS"),
                                "variables", Map.of("alpha", "1")))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.missingVariables[0]").value("beta"));

        // Nothing was queued: the failure happened before any row was written.
        mockMvc.perform(getAuthed("/api/v1/notifications", tenant.apiKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void optedOutChannelIsSuppressedRatherThanDropped() throws Exception {
        var tenant = createTenant("optout");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplateOnAllChannels(tenant.id(), "promo", "Deal {{x}}");
        recipientService.setPreference(tenant.id(), recipientId, Channel.SMS, true);

        String body = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "promo",
                                "channels", List.of("EMAIL", "SMS"),
                                "variables", Map.of("x", "1")))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        UUID notificationId = UUID.fromString(objectMapper.readTree(body).get("id").asString());
        var deliveries = deliveryRepository.findByNotificationIdOrderByChannelAsc(notificationId);

        // Both channels appear; the opted-out one is visible as SUPPRESSED with a stated reason.
        assertThat(deliveries).hasSize(2);
        var sms = deliveries.stream().filter(d -> d.getChannel() == Channel.SMS).findFirst().orElseThrow();
        assertThat(sms.getState()).isEqualTo(DeliveryState.SUPPRESSED);
        assertThat(sms.getSuppressionReason()).contains("opted out");
        assertThat(sms.getNextAttemptAt()).isNull();
    }

    @Test
    void disabledChannelAndMissingAddressAreSuppressed() throws Exception {
        var tenant = createTenant("suppress");
        fixture.publishedTemplateOnAllChannels(tenant.id(), "notice", "Body {{x}}");
        tenantServiceBean.updateChannel(tenant.id(), Channel.PUSH, false, null, null);

        UUID noAddress = fixture.recipientWithoutAddresses(tenant.id(), "ghost");

        String body = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", noAddress.toString(),
                                "templateKey", "notice",
                                "channels", List.of("EMAIL", "PUSH", "IN_APP"),
                                "variables", Map.of("x", "1")))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        UUID notificationId = UUID.fromString(objectMapper.readTree(body).get("id").asString());
        var byChannel = deliveryRepository.findByNotificationIdOrderByChannelAsc(notificationId).stream()
                .collect(java.util.stream.Collectors.toMap(d -> d.getChannel(), d -> d));

        assertThat(byChannel.get(Channel.EMAIL).getState()).isEqualTo(DeliveryState.SUPPRESSED);
        assertThat(byChannel.get(Channel.EMAIL).getSuppressionReason()).contains("no EMAIL address");
        assertThat(byChannel.get(Channel.PUSH).getState()).isEqualTo(DeliveryState.SUPPRESSED);
        assertThat(byChannel.get(Channel.PUSH).getSuppressionReason()).contains("disabled");
        // In-app needs no external address, so it still queues.
        assertThat(byChannel.get(Channel.IN_APP).getState()).isEqualTo(DeliveryState.PENDING);
    }

    @Test
    void notificationWithEveryChannelSuppressedIsItselfSuppressed() throws Exception {
        var tenant = createTenant("allsuppressed");
        fixture.publishedTemplateOnAllChannels(tenant.id(), "quiet", "Body {{x}}");
        UUID noAddress = fixture.recipientWithoutAddresses(tenant.id(), "unreachable");

        mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", noAddress.toString(),
                                "templateKey", "quiet",
                                "channels", List.of("EMAIL", "SMS"),
                                "variables", Map.of("x", "1")))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("SUPPRESSED"));
    }

    @Test
    void unpublishedTemplateIsRejected() throws Exception {
        var tenant = createTenant("nopub");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");

        mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "does-not-exist",
                                "channels", List.of("SMS")))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail",
                        org.hamcrest.Matchers.containsString("No published template")));
    }

    @Test
    void unknownRecipientIsNotFound() throws Exception {
        var tenant = createTenant("norecip");
        fixture.publishedTemplate(tenant.id(), "hello", Channel.SMS, null, "Hi {{x}}");

        mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", UUID.randomUUID().toString(),
                                "templateKey", "hello",
                                "channels", List.of("SMS"),
                                "variables", Map.of("x", "1")))))
                .andExpect(status().isNotFound());
    }

    @Test
    void scheduledSendIsQueuedForTheFuture() throws Exception {
        var tenant = createTenant("sched");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "later", Channel.SMS, null, "Soon {{x}}");
        Instant future = Instant.now().plus(2, ChronoUnit.HOURS);

        String body = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "later",
                                "channels", List.of("SMS"),
                                "variables", Map.of("x", "1"),
                                "scheduledAt", future.toString()))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        UUID notificationId = UUID.fromString(objectMapper.readTree(body).get("id").asString());
        var delivery = deliveryRepository.findByNotificationIdOrderByChannelAsc(notificationId).getFirst();

        assertThat(delivery.getNextAttemptAt()).isCloseTo(future, within(2, ChronoUnit.SECONDS));
    }

    @Test
    void scheduledAtInThePastIsTreatedAsImmediate() throws Exception {
        var tenant = createTenant("pastsched");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "now", Channel.SMS, null, "Now {{x}}");
        Instant past = Instant.now().minus(1, ChronoUnit.HOURS);

        String body = mockMvc.perform(authed(post("/api/v1/notifications"), tenant.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "now",
                                "channels", List.of("SMS"),
                                "variables", Map.of("x", "1"),
                                "scheduledAt", past.toString()))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        UUID notificationId = UUID.fromString(objectMapper.readTree(body).get("id").asString());
        var delivery = deliveryRepository.findByNotificationIdOrderByChannelAsc(notificationId).getFirst();

        assertThat(delivery.getNextAttemptAt()).isAfter(past);
    }

    @Test
    void tenantCannotReadAnotherTenantsNotification() throws Exception {
        var tenantA = createTenant("owner");
        var tenantB = createTenant("snoop");
        UUID recipientId = fixture.recipient(tenantA.id(), "user-1");
        fixture.publishedTemplate(tenantA.id(), "private", Channel.SMS, null, "Secret {{x}}");

        String body = mockMvc.perform(authed(post("/api/v1/notifications"), tenantA.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", recipientId.toString(),
                                "templateKey", "private",
                                "channels", List.of("SMS"),
                                "variables", Map.of("x", "1")))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        String notificationId = objectMapper.readTree(body).get("id").asString();

        mockMvc.perform(getAuthed("/api/v1/notifications/" + notificationId, tenantB.apiKey()))
                .andExpect(status().isNotFound());

        mockMvc.perform(authed(post("/api/v1/notifications/" + notificationId + "/cancel"),
                        tenantB.apiKey()))
                .andExpect(status().isNotFound());
    }

    @Test
    void recipientFromAnotherTenantCannotBeTargeted() throws Exception {
        var tenantA = createTenant("recipowner");
        var tenantB = createTenant("recipthief");
        UUID foreignRecipient = fixture.recipient(tenantA.id(), "user-1");
        fixture.publishedTemplate(tenantB.id(), "reach", Channel.SMS, null, "Hi {{x}}");

        mockMvc.perform(authed(post("/api/v1/notifications"), tenantB.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipientId", foreignRecipient.toString(),
                                "templateKey", "reach",
                                "channels", List.of("SMS"),
                                "variables", Map.of("x", "1")))))
                .andExpect(status().isNotFound());
    }
}
