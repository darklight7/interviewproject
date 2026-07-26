package com.example.notif.notification.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.notif.common.Channel;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param scheduledAt when to send; null or past means immediately
 * @param priority    0-9, higher is claimed first within a tenant
 */
public record SendNotificationRequest(
        @NotNull UUID recipientId,

        @jakarta.validation.constraints.NotBlank @Size(max = 120) String templateKey,

        @NotEmpty List<@NotNull Channel> channels,

        Map<String, String> variables,

        @Min(0) @Max(9) Integer priority,

        Instant scheduledAt) {
}
