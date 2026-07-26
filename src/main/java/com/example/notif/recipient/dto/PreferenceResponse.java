package com.example.notif.recipient.dto;

import java.time.Instant;

import com.example.notif.common.Channel;
import com.example.notif.recipient.RecipientPreference;

public record PreferenceResponse(Channel channel, boolean optedOut, Instant updatedAt) {

    public static PreferenceResponse from(RecipientPreference preference) {
        return new PreferenceResponse(
                preference.getChannel(), preference.isOptedOut(), preference.getUpdatedAt());
    }
}
