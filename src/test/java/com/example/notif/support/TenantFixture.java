package com.example.notif.support;

import java.util.List;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.recipient.RecipientService;
import com.example.notif.recipient.dto.UpsertRecipientRequest;
import com.example.notif.template.TemplateService;
import com.example.notif.template.dto.CreateTemplateRequest;

import org.springframework.stereotype.Component;

/**
 * Builds the tenant/recipient/template scaffolding that send tests need, so each test states only what
 * is specific to it.
 */
@Component
public class TenantFixture {

    private final RecipientService recipientService;
    private final TemplateService templateService;

    public TenantFixture(RecipientService recipientService, TemplateService templateService) {
        this.recipientService = recipientService;
        this.templateService = templateService;
    }

    /** A recipient reachable on every channel. */
    public UUID recipient(UUID tenantId, String externalId) {
        return recipientService.upsert(tenantId, new UpsertRecipientRequest(
                externalId,
                externalId + "@example.com",
                "+14155550123",
                List.of("fcm:" + externalId),
                "en-US",
                "UTC",
                null)).recipient().getId();
    }

    /** A recipient with no address on any external channel. */
    public UUID recipientWithoutAddresses(UUID tenantId, String externalId) {
        return recipientService.upsert(tenantId, new UpsertRecipientRequest(
                externalId, null, null, List.of(), "en-US", "UTC", null)).recipient().getId();
    }

    /** Creates and publishes a template so sends can resolve it. */
    public void publishedTemplate(UUID tenantId, String key, Channel channel, String subject,
                                  String body) {
        templateService.create(tenantId,
                new CreateTemplateRequest(key, channel, "en-US", subject, body, null));
        templateService.publish(tenantId, key, channel, "en-US", 1);
    }

    /** Publishes the same template across every channel, with channel-appropriate subjects. */
    public void publishedTemplateOnAllChannels(UUID tenantId, String key, String body) {
        for (Channel channel : Channel.values()) {
            String subject = channel == Channel.SMS ? null : "Subject for " + key;
            publishedTemplate(tenantId, key, channel, subject, body);
        }
    }
}
