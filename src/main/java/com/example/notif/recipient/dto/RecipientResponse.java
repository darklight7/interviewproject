package com.example.notif.recipient.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.notif.recipient.Recipient;
import com.example.notif.recipient.RecipientStatus;

public record RecipientResponse(
        UUID id,
        String externalId,
        String email,
        String phone,
        List<String> deviceTokens,
        String locale,
        String timezone,
        RecipientStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static RecipientResponse from(Recipient recipient) {
        return new RecipientResponse(
                recipient.getId(),
                recipient.getExternalId(),
                recipient.getEmail(),
                recipient.getPhone(),
                List.copyOf(recipient.getDeviceTokens()),
                recipient.getLocale(),
                recipient.getTimezone(),
                recipient.getStatus(),
                recipient.getCreatedAt(),
                recipient.getUpdatedAt());
    }
}
