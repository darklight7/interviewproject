package com.example.notif.recipient;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import com.example.notif.common.Channel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Address resolution and timezone handling are pure logic, so they are unit tested without a context.
 * Phase 4's fan-out depends on these exact semantics.
 */
class RecipientServiceTest {

    private final RecipientService service = new RecipientService(null, null, null);

    private Recipient recipient() {
        return new Recipient(UUID.randomUUID(), UUID.randomUUID(), "user-1", Instant.EPOCH);
    }

    @Test
    void resolvesEachChannelToItsOwnAddress() {
        Recipient recipient = recipient();
        recipient.setEmail("a@example.com");
        recipient.setPhone("+14155550123");
        recipient.setDeviceTokens(List.of("fcm:first", "fcm:second"));

        assertThat(service.resolveAddress(recipient, Channel.EMAIL)).contains("a@example.com");
        assertThat(service.resolveAddress(recipient, Channel.SMS)).contains("+14155550123");
        assertThat(service.resolveAddress(recipient, Channel.PUSH)).contains("fcm:first");
        assertThat(service.resolveAddress(recipient, Channel.IN_APP))
                .contains(recipient.getId().toString());
    }

    @Test
    void missingAddressResolvesToEmptyRatherThanThrowing() {
        Recipient recipient = recipient();

        assertThat(service.resolveAddress(recipient, Channel.EMAIL)).isEmpty();
        assertThat(service.resolveAddress(recipient, Channel.SMS)).isEmpty();
        assertThat(service.resolveAddress(recipient, Channel.PUSH)).isEmpty();
        // In-app always resolves: the recipient itself is the destination.
        assertThat(service.resolveAddress(recipient, Channel.IN_APP)).isPresent();
    }

    @Test
    void blankAndWhitespaceAddressesCountAsMissing() {
        Recipient recipient = recipient();
        recipient.setEmail("   ");
        recipient.setPhone("");
        recipient.setDeviceTokens(List.of("  ", "fcm:real"));

        assertThat(service.resolveAddress(recipient, Channel.EMAIL)).isEmpty();
        assertThat(service.resolveAddress(recipient, Channel.SMS)).isEmpty();
        // Blank tokens are skipped rather than selected.
        assertThat(service.resolveAddress(recipient, Channel.PUSH)).contains("fcm:real");
    }

    @Test
    void nullDeviceTokensAreNormalisedToAnEmptyList() {
        Recipient recipient = recipient();
        recipient.setDeviceTokens(null);

        assertThat(recipient.getDeviceTokens()).isEmpty();
        assertThat(service.resolveAddress(recipient, Channel.PUSH)).isEmpty();
    }

    @Test
    void zoneFallsBackToUtcForUnparseableStoredValue() {
        Recipient recipient = recipient();
        recipient.setTimezone("Asia/Kolkata");
        assertThat(service.zoneOf(recipient)).isEqualTo(ZoneId.of("Asia/Kolkata"));

        recipient.setTimezone("Nowhere/Nothing");
        assertThat(service.zoneOf(recipient)).isEqualTo(ZoneId.of("UTC"));
    }
}
