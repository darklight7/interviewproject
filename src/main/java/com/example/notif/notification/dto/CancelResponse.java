package com.example.notif.notification.dto;

import java.util.List;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.delivery.DeliveryState;

/**
 * Cancellation is best-effort per channel: anything already dispatched cannot be recalled, so the
 * response says exactly what was and was not cancelled rather than reporting a single outcome.
 */
public record CancelResponse(UUID notificationId, int cancelled, int notCancellable,
                             List<Item> results) {

    public record Item(UUID deliveryId, Channel channel, boolean cancelled, DeliveryState state,
                       String reason) {
    }
}
