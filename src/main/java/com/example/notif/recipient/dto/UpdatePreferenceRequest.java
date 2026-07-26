package com.example.notif.recipient.dto;

import com.example.notif.common.Channel;

import jakarta.validation.constraints.NotNull;

public record UpdatePreferenceRequest(@NotNull Channel channel, @NotNull Boolean optedOut) {
}
