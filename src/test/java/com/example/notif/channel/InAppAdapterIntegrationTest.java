package com.example.notif.channel;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.notif.channel.simulated.FaultInjector;
import com.example.notif.channel.simulated.SimulatedInAppAdapter;
import com.example.notif.common.Channel;
import com.example.notif.delivery.Delivery;
import com.example.notif.inapp.InAppMessageRepository;
import com.example.notif.notification.NotificationService;
import com.example.notif.notification.dto.SendNotificationRequest;
import com.example.notif.support.AbstractApiTest;
import com.example.notif.support.TenantFixture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The in-app adapter is the only one that really persists, so it needs a database to test.
 *
 * <p>Deliveries are created through the real send path rather than fabricated: {@code in_app_message}
 * has a foreign key to {@code delivery}, and inventing an id would only prove the test can bypass the
 * schema.
 */
class InAppAdapterIntegrationTest extends AbstractApiTest {

    @Autowired
    private SimulatedInAppAdapter adapter;

    @Autowired
    private InAppMessageRepository inAppMessageRepository;

    @Autowired
    private FaultInjector faultInjector;

    @Autowired
    private TenantFixture fixture;

    @Autowired
    private ChannelAdapterRegistry registry;

    @Autowired
    private NotificationService notificationService;

    @AfterEach
    void clearInjectorState() {
        faultInjector.reset();
        adapter.resetCounters();
    }

    /** Queues a real IN_APP notification and returns its delivery row. */
    private Delivery queueInAppDelivery(UUID tenantId, UUID recipientId, String templateKey) {
        NotificationService.SendResult result = notificationService.send(tenantId,
                new SendNotificationRequest(recipientId, templateKey, List.of(Channel.IN_APP),
                        Map.of("x", "1"), null, null),
                null);
        return result.deliveries().getFirst();
    }

    @Test
    void registryResolvesAnAdapterForEveryChannel() {
        for (Channel channel : Channel.values()) {
            assertThat(registry.get(channel)).isNotNull();
            assertThat(registry.get(channel).channel()).isEqualTo(channel);
        }
    }

    @Test
    void successfulSendWritesToTheInbox() {
        var tenant = createTenant("inapp");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "shipped", Channel.IN_APP,
                "Your order shipped", "Tracking {{x}}");
        Delivery delivery = queueInAppDelivery(tenant.id(), recipientId, "shipped");

        SendResult result = adapter.send(RenderedMessage.from(delivery, null, 1));

        assertThat(result.isSuccess()).isTrue();

        var stored = inAppMessageRepository.findByDeliveryId(delivery.getId());
        assertThat(stored).isPresent();
        assertThat(stored.get().getTitle()).isEqualTo("Your order shipped");
        assertThat(stored.get().getBody()).isEqualTo("Tracking 1");
        assertThat(stored.get().isRead()).isFalse();
        assertThat(stored.get().getRecipientId()).isEqualTo(recipientId);
    }

    @Test
    void failedSendWritesNothingToTheInbox() {
        var tenant = createTenant("inappfail");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "nope", Channel.IN_APP, "Nope", "Body {{x}}");
        Delivery delivery = queueInAppDelivery(tenant.id(), recipientId, "nope");

        faultInjector.script(Channel.IN_APP, SendOutcome.TRANSIENT_FAILURE);

        SendResult result = adapter.send(RenderedMessage.from(delivery, null, 1));

        assertThat(result.outcome()).isEqualTo(SendOutcome.TRANSIENT_FAILURE);
        assertThat(inAppMessageRepository.findByDeliveryId(delivery.getId())).isEmpty();
    }

    @Test
    void redeliveryOfTheSameDeliveryLeavesOneInboxMessage() {
        var tenant = createTenant("inappdup");
        UUID recipientId = fixture.recipient(tenant.id(), "user-1");
        fixture.publishedTemplate(tenant.id(), "once", Channel.IN_APP, "Once", "Only once {{x}}");
        Delivery delivery = queueInAppDelivery(tenant.id(), recipientId, "once");

        RenderedMessage message = RenderedMessage.from(delivery, null, 1);
        adapter.send(message);
        SendResult second = adapter.send(message);

        assertThat(second.duplicateSuppressed()).isTrue();
        // The recipient must not see the same notification twice in their inbox.
        assertThat(inAppMessageRepository
                .countByTenantIdAndRecipientIdAndReadAtIsNull(tenant.id(), recipientId))
                .isEqualTo(1);
    }
}
