package com.example.notif.notification.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.delivery.Delivery;
import com.example.notif.notification.Notification;
import com.example.notif.notification.NotificationStatus;

public record NotificationResponse(
        UUID id,
        UUID recipientId,
        String templateKey,
        List<Channel> requestedChannels,
        Map<String, String> variables,
        int priority,
        Instant scheduledAt,
        NotificationStatus status,
        String idempotencyKey,
        List<DeliverySummary> deliveries,
        Instant createdAt,
        Instant updatedAt) {

    public static NotificationResponse from(Notification notification, List<Delivery> deliveries) {
        return new NotificationResponse(
                notification.getId(),
                notification.getRecipientId(),
                notification.getTemplateKey(),
                notification.getRequestedChannels(),
                notification.getVariables(),
                notification.getPriority(),
                notification.getScheduledAt(),
                notification.getStatus(),
                notification.getIdempotencyKey(),
                deliveries.stream().map(DeliverySummary::from).toList(),
                notification.getCreatedAt(),
                notification.getUpdatedAt());
    }
}
