package com.example.notif.tenant.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.tenant.ChannelConfig;

public record ChannelConfigResponse(
        UUID id,
        Channel channel,
        boolean enabled,
        String senderIdentity,
        int maxAttempts,
        Instant updatedAt) {

    public static ChannelConfigResponse from(ChannelConfig config) {
        return new ChannelConfigResponse(
                config.getId(),
                config.getChannel(),
                config.isEnabled(),
                config.getSenderIdentity(),
                config.getMaxAttempts(),
                config.getUpdatedAt());
    }
}
