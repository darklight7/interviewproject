package com.example.notif.channel;

import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.delivery.Delivery;

/**
 * Everything a provider needs to send one message.
 *
 * <p>Content is already rendered — adapters never touch templates.
 *
 * @param dedupeKey stable across every retry of this delivery, and handed to the provider as its
 *                  idempotency key. This is what makes a retry after an ambiguous timeout safe.
 */
public record RenderedMessage(
        UUID deliveryId,
        UUID tenantId,
        UUID recipientId,
        Channel channel,
        String address,
        String subject,
        String body,
        String senderIdentity,
        String dedupeKey,
        int attemptNumber) {

    public static RenderedMessage from(Delivery delivery, String senderIdentity, int attemptNumber) {
        return new RenderedMessage(
                delivery.getId(),
                delivery.getTenantId(),
                delivery.getRecipientId(),
                delivery.getChannel(),
                delivery.getResolvedAddress(),
                delivery.getRenderedSubject(),
                delivery.getRenderedBody(),
                senderIdentity,
                delivery.getDedupeKey(),
                attemptNumber);
    }
}
