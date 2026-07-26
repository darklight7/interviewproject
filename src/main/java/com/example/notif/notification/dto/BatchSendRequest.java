package com.example.notif.notification.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

public record BatchSendRequest(@NotEmpty List<@Valid SendNotificationRequest> notifications) {
}
