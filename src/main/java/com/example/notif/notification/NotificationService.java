package com.example.notif.notification;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

import com.example.notif.common.ApiException;
import com.example.notif.common.Channel;
import com.example.notif.delivery.Delivery;
import com.example.notif.delivery.DeliveryRepository;
import com.example.notif.delivery.DeliveryState;
import com.example.notif.notification.dto.CancelResponse;
import com.example.notif.notification.dto.SendNotificationRequest;
import com.example.notif.recipient.Recipient;
import com.example.notif.recipient.RecipientService;
import com.example.notif.template.TemplateService;
import com.example.notif.tenant.ChannelConfig;
import com.example.notif.tenant.Tenant;
import com.example.notif.tenant.TenantService;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accepts send requests and turns them into durable outbox rows.
 *
 * <p>Nothing is dispatched here — Phase 6's engine claims the rows this writes.
 */
@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final DeliveryRepository deliveryRepository;
    private final RecipientService recipientService;
    private final TemplateService templateService;
    private final TenantService tenantService;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository,
                               DeliveryRepository deliveryRepository,
                               RecipientService recipientService,
                               TemplateService templateService,
                               TenantService tenantService,
                               Clock clock) {
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.recipientService = recipientService;
        this.templateService = templateService;
        this.tenantService = tenantService;
        this.clock = clock;
    }

    /**
     * Fans a request out into one delivery per requested channel.
     *
     * <p>Runs in its own transaction so a failure in one item of a batch cannot roll back its siblings.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SendResult send(UUID tenantId, SendNotificationRequest request, String idempotencyKey) {
        String requestHash = hashRequest(tenantId, request);

        if (idempotencyKey != null) {
            Optional<Notification> replay = findIdempotentReplay(tenantId, idempotencyKey, requestHash);
            if (replay.isPresent()) {
                Notification existing = replay.get();
                return new SendResult(existing,
                        deliveryRepository.findByNotificationIdOrderByChannelAsc(existing.getId()),
                        true);
            }
        }

        Tenant tenant = tenantService.get(tenantId);
        Recipient recipient = recipientService.get(tenantId, request.recipientId());
        Instant now = clock.instant();

        // Deduplicate channels: asking for EMAIL twice must not send twice.
        List<Channel> channels = new ArrayList<>(new LinkedHashSet<>(request.channels()));
        int priority = request.priority() == null ? 0 : request.priority();
        Instant runAt = request.scheduledAt() == null || request.scheduledAt().isBefore(now)
                ? now
                : request.scheduledAt();

        // Resolve and render everything before persisting anything: a variable mistake must fail the
        // request outright rather than leave half a notification queued.
        List<PreparedDelivery> prepared = new ArrayList<>();
        for (Channel channel : channels) {
            prepared.add(prepare(tenant, recipient, channel, request, now));
        }

        Notification notification = new Notification(UUID.randomUUID(), tenantId, recipient.getId(),
                request.templateKey(), channels, request.variables(), priority,
                request.scheduledAt(), idempotencyKey, requestHash, now);

        List<Delivery> deliveries = new ArrayList<>();
        for (PreparedDelivery item : prepared) {
            deliveries.add(item.toDelivery(tenantId, notification.getId(), recipient.getId(),
                    priority, runAt, now));
        }

        notification.setStatus(deriveStatus(deliveries));

        try {
            notificationRepository.save(notification);
            deliveryRepository.saveAll(deliveries);
            notificationRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            // Two concurrent requests raced on the same idempotency key. The unique index is the
            // arbiter; the loser re-reads the winner's row rather than failing the caller.
            if (idempotencyKey != null) {
                return notificationRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey)
                        .map(winner -> new SendResult(winner,
                                deliveryRepository.findByNotificationIdOrderByChannelAsc(winner.getId()),
                                true))
                        .orElseThrow(() -> ex);
            }
            throw ex;
        }

        return new SendResult(notification, deliveries, false);
    }

    /**
     * Decides what happens to one channel, and renders it if it will actually be sent.
     *
     * <p>A channel that cannot be delivered produces a {@code SUPPRESSED} row rather than an error:
     * "this recipient opted out of SMS" is a normal outcome, not a bad request. A missing template or a
     * missing variable *is* an error, because those are the tenant's mistakes to fix.
     */
    private PreparedDelivery prepare(Tenant tenant, Recipient recipient, Channel channel,
                                     SendNotificationRequest request, Instant now) {
        ChannelConfig config = tenantService.getChannel(tenant.getId(), channel);

        if (!config.isEnabled()) {
            return PreparedDelivery.suppressed(channel, config.getMaxAttempts(),
                    "Channel %s is disabled for this tenant".formatted(channel));
        }
        if (!recipient.isActive()) {
            return PreparedDelivery.suppressed(channel, config.getMaxAttempts(),
                    "Recipient is inactive");
        }
        if (recipientService.isOptedOut(tenant.getId(), recipient.getId(), channel)) {
            return PreparedDelivery.suppressed(channel, config.getMaxAttempts(),
                    "Recipient has opted out of %s".formatted(channel));
        }

        Optional<String> address = recipientService.resolveAddress(recipient, channel);
        if (address.isEmpty()) {
            return PreparedDelivery.suppressed(channel, config.getMaxAttempts(),
                    "Recipient has no %s address".formatted(channel));
        }

        TemplateService.ResolvedTemplate resolved = templateService
                .resolveForSend(tenant.getId(), request.templateKey(), channel,
                        recipient.getLocale(), tenant.getDefaultLocale())
                .orElseThrow(() -> new ApiException.UnprocessableException(
                        "No published template '%s' for channel %s".formatted(
                                request.templateKey(), channel)));

        TemplateService.RenderedContent content =
                templateService.render(resolved.version(), channel, request.variables());

        return PreparedDelivery.queued(channel, address.get(), resolved.version().getId(),
                content.subject(), content.body(), config.getMaxAttempts());
    }

    /**
     * Returns the original notification when this idempotency key was already used with an identical
     * request body; rejects reuse with a different body.
     */
    private Optional<Notification> findIdempotentReplay(UUID tenantId, String idempotencyKey,
                                                        String requestHash) {
        Optional<Notification> existing =
                notificationRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
        if (existing.isEmpty()) {
            return Optional.empty();
        }

        Notification notification = existing.get();
        if (!requestHash.equals(notification.getRequestHash())) {
            throw new ApiException.ConflictException(
                    "Idempotency-Key '%s' was already used with a different request body"
                            .formatted(idempotencyKey));
        }
        return existing;
    }

    @Transactional(readOnly = true)
    public SendResult get(UUID tenantId, UUID notificationId) {
        Notification notification = notificationRepository.findByIdAndTenantId(notificationId, tenantId)
                .orElseThrow(() -> ApiException.NotFoundException.of("Notification", notificationId));
        return new SendResult(notification,
                deliveryRepository.findByNotificationIdOrderByChannelAsc(notificationId), false);
    }

    @Transactional(readOnly = true)
    public Page<Notification> search(UUID tenantId, NotificationStatus status, UUID recipientId,
                                     Channel channel, Instant from, Instant to, Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(),
                        pageable.getPageSize(),
                        org.springframework.data.domain.Sort.by(
                                org.springframework.data.domain.Sort.Direction.DESC, "createdAt"));

        return notificationRepository.findAll(
                NotificationSpecifications.filter(tenantId, status, recipientId, channel, from, to),
                sorted);
    }

    @Transactional(readOnly = true)
    public List<Delivery> deliveriesOf(UUID notificationId) {
        return deliveryRepository.findByNotificationIdOrderByChannelAsc(notificationId);
    }

    /**
     * Cancels whatever is still queued. Deliveries already in flight or finished are reported back
     * untouched rather than silently ignored.
     */
    @Transactional
    public CancelResponse cancel(UUID tenantId, UUID notificationId) {
        Notification notification = notificationRepository.findByIdAndTenantId(notificationId, tenantId)
                .orElseThrow(() -> ApiException.NotFoundException.of("Notification", notificationId));

        List<Delivery> deliveries = deliveryRepository.findByNotificationIdOrderByChannelAsc(notificationId);
        Instant now = clock.instant();

        List<CancelResponse.Item> items = new ArrayList<>();
        int cancelled = 0;
        for (Delivery delivery : deliveries) {
            if (delivery.isCancellable()) {
                delivery.cancel(now);
                cancelled++;
                items.add(new CancelResponse.Item(delivery.getId(), delivery.getChannel(), true,
                        DeliveryState.CANCELLED, null));
            } else {
                items.add(new CancelResponse.Item(delivery.getId(), delivery.getChannel(), false,
                        delivery.getState(), reasonNotCancellable(delivery.getState())));
            }
        }

        notification.setStatus(deriveStatus(deliveries));
        notification.touch(now);

        return new CancelResponse(notificationId, cancelled, deliveries.size() - cancelled, items);
    }

    /**
     * Recomputes a notification's status from its deliveries.
     *
     * <p>Suppressed channels are excluded from the success/failure judgement: a notification whose SMS
     * was opted out but whose email was delivered is DELIVERED, not PARTIALLY_DELIVERED. Only when every
     * channel was suppressed does the notification itself become SUPPRESSED.
     */
    public static NotificationStatus deriveStatus(List<Delivery> deliveries) {
        if (deliveries.isEmpty()) {
            return NotificationStatus.SUPPRESSED;
        }
        if (deliveries.stream().anyMatch(d -> !d.getState().isTerminal())) {
            return NotificationStatus.PENDING;
        }

        List<Delivery> attempted = deliveries.stream()
                .filter(d -> d.getState() != DeliveryState.SUPPRESSED)
                .toList();

        if (attempted.isEmpty()) {
            return NotificationStatus.SUPPRESSED;
        }
        if (attempted.stream().allMatch(d -> d.getState() == DeliveryState.CANCELLED)) {
            return NotificationStatus.CANCELLED;
        }

        boolean anySuccess = attempted.stream().anyMatch(d -> d.getState().isSuccess());
        boolean allSuccess = attempted.stream().allMatch(d -> d.getState().isSuccess());

        if (allSuccess) {
            return NotificationStatus.DELIVERED;
        }
        return anySuccess ? NotificationStatus.PARTIALLY_DELIVERED : NotificationStatus.FAILED;
    }

    private static String reasonNotCancellable(DeliveryState state) {
        return switch (state) {
            case IN_FLIGHT -> "Already handed to the provider";
            case DELIVERED -> "Already delivered";
            case FAILED, DEAD_LETTER -> "Already finished unsuccessfully";
            case SUPPRESSED -> "Was never going to be sent";
            case CANCELLED -> "Already cancelled";
            case PENDING -> "";
        };
    }

    /**
     * Stable hash of the meaningful request content, used to detect idempotency-key reuse with a
     * different body. Channels and variables are sorted so that key order in the JSON does not change
     * the hash.
     */
    private static String hashRequest(UUID tenantId, SendNotificationRequest request) {
        StringBuilder canonical = new StringBuilder()
                .append(tenantId).append('|')
                .append(request.recipientId()).append('|')
                .append(request.templateKey()).append('|')
                .append(request.channels().stream().map(Enum::name).sorted().toList()).append('|')
                .append(request.priority() == null ? 0 : request.priority()).append('|')
                .append(request.scheduledAt()).append('|');

        Map<String, String> sorted = new TreeMap<>(
                request.variables() == null ? Map.of() : request.variables());
        sorted.forEach((k, v) -> canonical.append(k).append('=').append(v).append(';'));

        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the platform", ex);
        }
    }

    /** Intermediate result of deciding and rendering one channel, before any row exists. */
    private record PreparedDelivery(Channel channel, boolean suppressed, String suppressionReason,
                                    String address, UUID templateVersionId, String subject, String body,
                                    int maxAttempts) {

        static PreparedDelivery suppressed(Channel channel, int maxAttempts, String reason) {
            return new PreparedDelivery(channel, true, reason, null, null, null, null, maxAttempts);
        }

        static PreparedDelivery queued(Channel channel, String address, UUID templateVersionId,
                                       String subject, String body, int maxAttempts) {
            return new PreparedDelivery(channel, false, null, address, templateVersionId, subject, body,
                    maxAttempts);
        }

        Delivery toDelivery(UUID tenantId, UUID notificationId, UUID recipientId, int priority,
                            Instant runAt, Instant now) {
            if (suppressed) {
                return Delivery.suppressed(tenantId, notificationId, recipientId, channel,
                        suppressionReason, maxAttempts, now);
            }
            return Delivery.queued(tenantId, notificationId, recipientId, channel, address,
                    templateVersionId, subject, body, maxAttempts, priority, runAt, now);
        }
    }

    /** @param idempotentReplay true when this returned an existing notification instead of creating one */
    public record SendResult(Notification notification, List<Delivery> deliveries,
                             boolean idempotentReplay) {
    }
}
