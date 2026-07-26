package com.example.notif.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.delivery.Delivery;
import com.example.notif.delivery.DeliveryState;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Status derivation decides what a caller sees for a multi-channel send, so its edge cases are pinned
 * here as pure unit tests rather than inferred from integration runs.
 */
class NotificationStatusDerivationTest {

    private static Delivery deliveryIn(DeliveryState state) {
        Delivery delivery = state == DeliveryState.SUPPRESSED
                ? Delivery.suppressed(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        Channel.SMS, "reason", 5, Instant.EPOCH)
                : Delivery.queued(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Channel.SMS,
                        "addr", null, null, "body", 5, 0, Instant.EPOCH, Instant.EPOCH);
        if (state != DeliveryState.SUPPRESSED) {
            forceState(delivery, state);
        }
        return delivery;
    }

    /** The state setter is package-private by design, so reflection stands in for the state machine. */
    private static void forceState(Delivery delivery, DeliveryState state) {
        try {
            var field = Delivery.class.getDeclaredField("state");
            field.setAccessible(true);
            field.set(delivery, state);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void anyNonTerminalDeliveryKeepsTheNotificationPending() {
        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.DELIVERED), deliveryIn(DeliveryState.PENDING))))
                .isEqualTo(NotificationStatus.PENDING);

        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.IN_FLIGHT))))
                .isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void allDeliveredIsDelivered() {
        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.DELIVERED), deliveryIn(DeliveryState.DELIVERED))))
                .isEqualTo(NotificationStatus.DELIVERED);
    }

    @Test
    void mixedSuccessAndFailureIsPartiallyDelivered() {
        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.DELIVERED), deliveryIn(DeliveryState.DEAD_LETTER))))
                .isEqualTo(NotificationStatus.PARTIALLY_DELIVERED);
    }

    @Test
    void allFailedIsFailed() {
        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.FAILED), deliveryIn(DeliveryState.DEAD_LETTER))))
                .isEqualTo(NotificationStatus.FAILED);
    }

    @Test
    void suppressedChannelsDoNotDragASuccessfulSendDownToPartial() {
        // Opting out of SMS must not make a successfully delivered email look like a partial failure.
        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.DELIVERED), deliveryIn(DeliveryState.SUPPRESSED))))
                .isEqualTo(NotificationStatus.DELIVERED);
    }

    @Test
    void everyChannelSuppressedMakesTheNotificationSuppressed() {
        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.SUPPRESSED), deliveryIn(DeliveryState.SUPPRESSED))))
                .isEqualTo(NotificationStatus.SUPPRESSED);
    }

    @Test
    void allCancelledIsCancelled() {
        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.CANCELLED), deliveryIn(DeliveryState.CANCELLED))))
                .isEqualTo(NotificationStatus.CANCELLED);
    }

    @Test
    void cancelledAlongsideDeliveredCountsAsPartial() {
        assertThat(NotificationService.deriveStatus(List.of(
                deliveryIn(DeliveryState.DELIVERED), deliveryIn(DeliveryState.CANCELLED))))
                .isEqualTo(NotificationStatus.PARTIALLY_DELIVERED);
    }

    @Test
    void noDeliveriesAtAllIsSuppressed() {
        assertThat(NotificationService.deriveStatus(List.of()))
                .isEqualTo(NotificationStatus.SUPPRESSED);
    }
}
