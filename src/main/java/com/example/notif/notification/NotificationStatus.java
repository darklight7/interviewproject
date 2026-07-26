package com.example.notif.notification;

/**
 * Aggregate status of a notification, derived from the states of its per-channel deliveries.
 */
public enum NotificationStatus {

    /** At least one delivery is still queued or in flight. */
    PENDING,

    /** Every delivery finished; some succeeded and some did not. */
    PARTIALLY_DELIVERED,

    /** Every attempted delivery succeeded. */
    DELIVERED,

    /** Every attempted delivery failed. */
    FAILED,

    /** Cancelled before anything was dispatched. */
    CANCELLED,

    /** Nothing was attempted at all: every requested channel was suppressed by policy. */
    SUPPRESSED
}
