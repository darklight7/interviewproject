package com.example.notif.channel;

import java.util.UUID;

import com.example.notif.channel.simulated.FaultInjector;
import com.example.notif.channel.simulated.SimulatedEmailAdapter;
import com.example.notif.channel.simulated.SimulatedProviderProperties;
import com.example.notif.channel.simulated.SimulatedPushAdapter;
import com.example.notif.channel.simulated.SimulatedSmsAdapter;
import com.example.notif.common.Channel;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Adapter behaviour without a Spring context. Outcomes are scripted rather than sampled, because a test
 * of retry semantics that depends on a random failure rate is a flaky test.
 */
class SimulatedAdapterTest {

    private FaultInjector faultInjector;
    private SimulatedEmailAdapter email;
    private SimulatedSmsAdapter sms;
    private SimulatedPushAdapter push;

    @BeforeEach
    void setUp() {
        faultInjector = new FaultInjector(new SimulatedProviderProperties());
        email = new SimulatedEmailAdapter(faultInjector);
        sms = new SimulatedSmsAdapter(faultInjector);
        push = new SimulatedPushAdapter(faultInjector);
    }

    private RenderedMessage message(Channel channel, String address, String subject, String body) {
        return new RenderedMessage(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), channel,
                address, subject, body, "sender", UUID.randomUUID().toString(), 1);
    }

    private RenderedMessage withDedupeKey(Channel channel, String address, String dedupeKey) {
        return new RenderedMessage(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), channel,
                address, "Subject", "Body", "sender", dedupeKey, 1);
    }

    @Test
    void deliversSuccessfullyUnderDefaultQuietSettings() {
        SendResult result = email.send(message(Channel.EMAIL, "a@example.com", "Hi", "Body"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.providerMessageId()).startsWith("email-");
        assertThat(email.sendCount()).isEqualTo(1);
    }

    @Test
    void scriptedOutcomesAreConsumedInOrder() {
        faultInjector.script(Channel.EMAIL, SendOutcome.TRANSIENT_FAILURE,
                SendOutcome.TRANSIENT_FAILURE, SendOutcome.SUCCESS);

        assertThat(email.send(message(Channel.EMAIL, "a@example.com", "s", "b")).outcome())
                .isEqualTo(SendOutcome.TRANSIENT_FAILURE);
        assertThat(email.send(message(Channel.EMAIL, "a@example.com", "s", "b")).outcome())
                .isEqualTo(SendOutcome.TRANSIENT_FAILURE);
        assertThat(email.send(message(Channel.EMAIL, "a@example.com", "s", "b")).outcome())
                .isEqualTo(SendOutcome.SUCCESS);
        // Script exhausted: falls back to the configured (quiet) probabilities.
        assertThat(email.send(message(Channel.EMAIL, "a@example.com", "s", "b")).isSuccess()).isTrue();
    }

    @Test
    void sameDedupeKeyIsSentOnceAndSuppressedThereafter() {
        String key = "stable-key";

        SendResult first = email.send(withDedupeKey(Channel.EMAIL, "a@example.com", key));
        SendResult second = email.send(withDedupeKey(Channel.EMAIL, "a@example.com", key));

        assertThat(first.isSuccess()).isTrue();
        assertThat(first.duplicateSuppressed()).isFalse();

        // The duplicate still reports success — the message is out there exactly once, which is the
        // desired outcome — but is flagged so it is observable.
        assertThat(second.isSuccess()).isTrue();
        assertThat(second.duplicateSuppressed()).isTrue();

        assertThat(email.sendCount()).isEqualTo(1);
        assertThat(email.duplicateSuppressedCount()).isEqualTo(1);
    }

    @Test
    void transientFailureDoesNotConsumeTheDedupeKeySoTheRetryCanSucceed() {
        String key = "retry-me";
        faultInjector.script(Channel.EMAIL, SendOutcome.TRANSIENT_FAILURE, SendOutcome.SUCCESS);

        SendResult failed = email.send(withDedupeKey(Channel.EMAIL, "a@example.com", key));
        assertThat(failed.outcome()).isEqualTo(SendOutcome.TRANSIENT_FAILURE);
        assertThat(email.hasSeen(key)).isFalse();

        // If the failed attempt had claimed the key, this retry would be swallowed as a duplicate and
        // the message would never arrive.
        SendResult retry = email.send(withDedupeKey(Channel.EMAIL, "a@example.com", key));
        assertThat(retry.isSuccess()).isTrue();
        assertThat(retry.duplicateSuppressed()).isFalse();
        assertThat(email.sendCount()).isEqualTo(1);
    }

    @Test
    void timeoutClaimsTheDedupeKeySoARetryCannotDoubleDeliver() {
        String key = "ambiguous";
        faultInjector.script(Channel.EMAIL, SendOutcome.TIMEOUT, SendOutcome.SUCCESS);

        SendResult timedOut = email.send(withDedupeKey(Channel.EMAIL, "a@example.com", key));
        assertThat(timedOut.outcome()).isEqualTo(SendOutcome.TIMEOUT);
        assertThat(timedOut.outcome().isRetryable()).isTrue();

        // A timeout is ambiguous: the provider may already have sent it. The key stays claimed, so the
        // retry is suppressed rather than delivering a second copy.
        assertThat(email.hasSeen(key)).isTrue();

        SendResult retry = email.send(withDedupeKey(Channel.EMAIL, "a@example.com", key));
        assertThat(retry.isSuccess()).isTrue();
        assertThat(retry.duplicateSuppressed()).isTrue();
        assertThat(email.sendCount()).isZero();
    }

    @Test
    void permanentFailureIsNotRetryable() {
        faultInjector.script(Channel.EMAIL, SendOutcome.PERMANENT_FAILURE);

        SendResult result = email.send(message(Channel.EMAIL, "a@example.com", "s", "b"));

        assertThat(result.outcome()).isEqualTo(SendOutcome.PERMANENT_FAILURE);
        assertThat(result.outcome().isRetryable()).isFalse();
    }

    @Test
    void invalidEmailAddressIsRejectedPermanentlyWithoutContactingTheProvider() {
        faultInjector.script(Channel.EMAIL, SendOutcome.SUCCESS);

        SendResult result = email.send(message(Channel.EMAIL, "not-an-address", "s", "b"));

        assertThat(result.outcome()).isEqualTo(SendOutcome.PERMANENT_FAILURE);
        assertThat(result.errorCode()).isEqualTo("INVALID_ADDRESS");
        // Validation short-circuits before the script is consumed.
        assertThat(email.sendCount()).isZero();
    }

    @Test
    void emailWithoutSubjectIsRejected() {
        assertThat(email.send(message(Channel.EMAIL, "a@example.com", "  ", "b")).errorCode())
                .isEqualTo("MISSING_SUBJECT");
    }

    @Test
    void oversizedSmsIsRejectedPermanently() {
        String tooLong = "x".repeat(161);

        SendResult result = sms.send(message(Channel.SMS, "+14155550123", null, tooLong));

        assertThat(result.outcome()).isEqualTo(SendOutcome.PERMANENT_FAILURE);
        assertThat(result.errorCode()).isEqualTo("BODY_TOO_LONG");
    }

    @Test
    void smsAtExactlyTheLimitIsAccepted() {
        SendResult result = sms.send(message(Channel.SMS, "+14155550123", null, "x".repeat(160)));

        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    void smsRequiresAnE164Number() {
        assertThat(sms.send(message(Channel.SMS, "5551234", null, "hi")).errorCode())
                .isEqualTo("INVALID_NUMBER");
    }

    @Test
    void pushRequiresADeviceToken() {
        assertThat(push.send(message(Channel.PUSH, "", "title", "body")).errorCode())
                .isEqualTo("NO_DEVICE_TOKEN");
    }

    @Test
    void scriptsAreScopedPerChannel() {
        faultInjector.script(Channel.EMAIL, SendOutcome.PERMANENT_FAILURE);

        // Scripting email must not affect SMS.
        assertThat(sms.send(message(Channel.SMS, "+14155550123", null, "hi")).isSuccess()).isTrue();
        assertThat(email.send(message(Channel.EMAIL, "a@example.com", "s", "b")).outcome())
                .isEqualTo(SendOutcome.PERMANENT_FAILURE);
    }

    @Test
    void resetClearsScriptsAndCounters() {
        faultInjector.script(Channel.EMAIL, SendOutcome.PERMANENT_FAILURE);
        faultInjector.reset();
        email.resetCounters();

        assertThat(email.send(message(Channel.EMAIL, "a@example.com", "s", "b")).isSuccess()).isTrue();
        assertThat(email.sendCount()).isEqualTo(1);
    }
}
