package com.example.notif.notification.dto;

import java.util.List;

/**
 * Per-item outcome for a batch send.
 *
 * <p>A batch is not atomic: one bad item must not reject the other 999. Each item reports its own
 * result, and the caller sees exactly which ones need fixing.
 */
public record BatchSendResponse(int requested, int accepted, int rejected, List<Item> results) {

    public record Item(int index, boolean accepted, NotificationResponse notification,
                       String error, List<String> missingVariables) {

        public static Item ok(int index, NotificationResponse notification) {
            return new Item(index, true, notification, null, null);
        }

        public static Item failed(int index, String error, List<String> missingVariables) {
            return new Item(index, false, null, error,
                    missingVariables == null || missingVariables.isEmpty() ? null : missingVariables);
        }
    }
}
