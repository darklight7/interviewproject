package com.example.notif.channel;

/**
 * How a provider call ended.
 *
 * <p>The distinction between transient and permanent is the single most important thing an adapter
 * reports: it decides whether the delivery is retried with backoff or fails immediately. Retrying a
 * permanent failure wastes the queue; failing a transient one loses a message that would have gone
 * through moments later.
 */
public enum SendOutcome {

    /** The provider accepted the message. */
    SUCCESS,

    /** A temporary condition — provider 5xx, throttling, connection reset. Retry with backoff. */
    TRANSIENT_FAILURE,

    /** The message can never succeed — malformed address, rejected content. Do not retry. */
    PERMANENT_FAILURE,

    /**
     * No response arrived in time. Treated as transient for retry purposes, but genuinely ambiguous:
     * the provider may or may not have sent it, which is exactly why the dedupe key exists.
     */
    TIMEOUT,

    /** Deferred by the rate limiter before reaching the provider. Requeued, never counted as failure. */
    RATE_LIMITED;

    public boolean isRetryable() {
        return this == TRANSIENT_FAILURE || this == TIMEOUT;
    }
}
