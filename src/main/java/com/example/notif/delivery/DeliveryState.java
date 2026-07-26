package com.example.notif.delivery;

/**
 * Lifecycle of a single delivery.
 *
 * <p>Legal transitions are enforced centrally by the state machine in Phase 6; this enum only describes
 * the states themselves.
 *
 * <pre>
 *   PENDING -> IN_FLIGHT -> DELIVERED | FAILED | DEAD_LETTER
 *      ^           |
 *      +-----------+   transient failure, rate-limit deferral,
 *                      quiet-hours deferral, or reaper recovery
 * </pre>
 */
public enum DeliveryState {

    /** Queued and waiting for {@code next_attempt_at} to arrive. */
    PENDING,

    /** Claimed by a dispatch worker. Returns to PENDING if the attempt fails transiently or stalls. */
    IN_FLIGHT,

    /** The provider accepted it. Terminal. */
    DELIVERED,

    /** Permanently rejected — a retry could not help. Terminal. */
    FAILED,

    /** Retries were exhausted. Terminal, but replayable from the dead-letter queue. */
    DEAD_LETTER,

    /**
     * Never attempted, by policy: the recipient opted out, the channel is disabled, or no address
     * exists for it. Recorded rather than dropped so the outcome stays visible in reports.
     */
    SUPPRESSED,

    /** Cancelled before dispatch. Terminal. */
    CANCELLED;

    public boolean isTerminal() {
        return this == DELIVERED || this == FAILED || this == DEAD_LETTER
                || this == SUPPRESSED || this == CANCELLED;
    }

    /** Whether this state represents an outcome the provider actually accepted. */
    public boolean isSuccess() {
        return this == DELIVERED;
    }
}
