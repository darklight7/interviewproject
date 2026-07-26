package com.example.notif.notification.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.delivery.Delivery;
import com.example.notif.delivery.DeliveryState;

/**
 * @param suppressionReason why this channel will never be attempted, when state is SUPPRESSED
 */
public record DeliverySummary(
        UUID id,
        Channel channel,
        DeliveryState state,
        String resolvedAddress,
        int attemptCount,
        int maxAttempts,
        Instant nextAttemptAt,
        String suppressionReason,
        String lastError) {

    public static DeliverySummary from(Delivery delivery) {
        return new DeliverySummary(
                delivery.getId(),
                delivery.getChannel(),
                delivery.getState(),
                delivery.getResolvedAddress(),
                delivery.getAttemptCount(),
                delivery.getMaxAttempts(),
                delivery.getNextAttemptAt(),
                delivery.getSuppressionReason(),
                delivery.getLastError());
    }
}
