package com.example.notif.channel.simulated;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.example.notif.channel.ChannelAdapter;
import com.example.notif.channel.RenderedMessage;
import com.example.notif.channel.SendOutcome;
import com.example.notif.channel.SendResult;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared behaviour of the simulated providers: dedupe, latency, fault injection and counters.
 *
 * <p>The dedupe set is the important part. A real provider deduplicates on the idempotency key it was
 * given; this stands in for that. Without it, a retry after a {@link SendOutcome#TIMEOUT} — where the
 * first call may well have succeeded — would deliver the message a second time, and the service's
 * "no duplicate deliveries on retry" claim would be untestable.
 *
 * <p>State is in-memory and per-instance, which is honest about what this is: a stand-in that makes the
 * engine's behaviour observable, not a durable provider.
 */
public abstract class AbstractSimulatedAdapter implements ChannelAdapter {

    private static final Logger log = LoggerFactory.getLogger(AbstractSimulatedAdapter.class);

    private final Set<String> seenDedupeKeys = ConcurrentHashMap.newKeySet();
    private final AtomicInteger sendCount = new AtomicInteger();
    private final AtomicInteger duplicateSuppressedCount = new AtomicInteger();

    protected final FaultInjector faultInjector;

    protected AbstractSimulatedAdapter(FaultInjector faultInjector) {
        this.faultInjector = faultInjector;
    }

    @Override
    public SendResult send(RenderedMessage message) {
        long started = System.nanoTime();

        // Channel-specific rejections are permanent: retrying a 300-character SMS will never help.
        Optional<SendResult> rejection = validate(message);
        if (rejection.isPresent()) {
            return rejection.get();
        }

        // Dedupe before anything else. The key is stable across retries, so a redelivery of work whose
        // first attempt already reached the provider is suppressed rather than sent twice.
        if (!seenDedupeKeys.add(message.dedupeKey())) {
            duplicateSuppressedCount.incrementAndGet();
            log.debug("Suppressed duplicate send for dedupe key {} on {}",
                    message.dedupeKey(), channel());
            return SendResult.duplicate("dup-" + message.dedupeKey(), elapsedMs(started));
        }

        sleepFor(faultInjector.nextLatencyMs(channel()));
        SendOutcome outcome = faultInjector.nextOutcome(channel());

        if (outcome != SendOutcome.SUCCESS) {
            // A failed attempt must not consume the dedupe key, or the retry it is meant to trigger
            // would be suppressed as a duplicate and the message would never arrive.
            //
            // TIMEOUT is the deliberate exception: the provider may already have sent it, so the key
            // stays claimed and the retry is suppressed. That is what makes an ambiguous timeout safe.
            if (outcome != SendOutcome.TIMEOUT) {
                seenDedupeKeys.remove(message.dedupeKey());
            }
            return failureFor(outcome, elapsedMs(started));
        }

        onDelivered(message);
        return SendResult.success(providerMessageId(), elapsedMs(started));
    }

    /**
     * Channel-specific validation. Returning a result rejects the send without contacting the provider.
     */
    protected Optional<SendResult> validate(RenderedMessage message) {
        return Optional.empty();
    }

    /** Hook for adapters that must persist something on success, i.e. the in-app inbox. */
    protected void onDelivered(RenderedMessage message) {
        // no-op by default
    }

    /** How many messages this adapter actually delivered. Used by tests and the demo. */
    public int sendCount() {
        return sendCount.get();
    }

    /** How many sends were suppressed as duplicates — the proof that retries do not double-deliver. */
    public int duplicateSuppressedCount() {
        return duplicateSuppressedCount.get();
    }

    public boolean hasSeen(String dedupeKey) {
        return seenDedupeKeys.contains(dedupeKey);
    }

    public void resetCounters() {
        seenDedupeKeys.clear();
        sendCount.set(0);
        duplicateSuppressedCount.set(0);
    }

    protected String providerMessageId() {
        sendCount.incrementAndGet();
        return channel().name().toLowerCase() + "-" + UUID.randomUUID();
    }

    private SendResult failureFor(SendOutcome outcome, long latencyMs) {
        return switch (outcome) {
            case TRANSIENT_FAILURE -> SendResult.transientFailure(
                    "503", "Simulated provider temporarily unavailable", latencyMs);
            case PERMANENT_FAILURE -> SendResult.permanentFailure(
                    "400", "Simulated provider rejected the message", latencyMs);
            case TIMEOUT -> SendResult.timeout(latencyMs);
            default -> throw new IllegalArgumentException("Not a failure outcome: " + outcome);
        };
    }

    private static void sleepFor(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static long elapsedMs(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
