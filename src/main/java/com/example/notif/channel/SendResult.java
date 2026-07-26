package com.example.notif.channel;

/**
 * The result of one provider call.
 *
 * @param duplicateSuppressed true when the provider recognised the dedupe key and did not send again.
 *                            Reported as success — the message is out there exactly once, which is the
 *                            point — but surfaced separately so tests and reports can see it happened.
 */
public record SendResult(
        SendOutcome outcome,
        String providerMessageId,
        String errorCode,
        String errorMessage,
        long latencyMs,
        boolean duplicateSuppressed) {

    public static SendResult success(String providerMessageId, long latencyMs) {
        return new SendResult(SendOutcome.SUCCESS, providerMessageId, null, null, latencyMs, false);
    }

    public static SendResult duplicate(String providerMessageId, long latencyMs) {
        return new SendResult(SendOutcome.SUCCESS, providerMessageId, null, null, latencyMs, true);
    }

    public static SendResult transientFailure(String code, String message, long latencyMs) {
        return new SendResult(SendOutcome.TRANSIENT_FAILURE, null, code, message, latencyMs, false);
    }

    public static SendResult permanentFailure(String code, String message, long latencyMs) {
        return new SendResult(SendOutcome.PERMANENT_FAILURE, null, code, message, latencyMs, false);
    }

    public static SendResult timeout(long latencyMs) {
        return new SendResult(SendOutcome.TIMEOUT, null, "TIMEOUT",
                "No response from provider within the timeout", latencyMs, false);
    }

    public boolean isSuccess() {
        return outcome == SendOutcome.SUCCESS;
    }
}
