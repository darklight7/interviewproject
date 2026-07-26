package com.example.notif.delivery;

import java.time.Instant;
import java.util.UUID;

import com.example.notif.common.Channel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * An outbox row: one attemptable delivery of one notification over one channel.
 *
 * <p>Rendered content is snapshotted here at enqueue time rather than re-rendered at dispatch, for three
 * reasons: a variable mistake fails the API call instead of surfacing later as a dead letter; the row is
 * a faithful audit record of what was actually sent even after the template changes; and the dispatch
 * worker stays free of template lookups on its hot path.
 *
 * <p>{@code dedupeKey} is stable across retries and is handed to the provider as its idempotency key,
 * which is what prevents a retry after an ambiguous timeout from delivering twice.
 */
@Entity
@Table(name = "delivery")
public class Delivery {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "notification_id", nullable = false, updatable = false)
    private UUID notificationId;

    @Column(name = "recipient_id", nullable = false, updatable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Channel channel;

    @Column(name = "resolved_address")
    private String resolvedAddress;

    @Column(name = "template_version_id")
    private UUID templateVersionId;

    @Column(name = "rendered_subject")
    private String renderedSubject;

    @Column(name = "rendered_body")
    private String renderedBody;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeliveryState state;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(nullable = false)
    private int priority;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "dedupe_key", nullable = false, updatable = false)
    private String dedupeKey;

    @Column(name = "locked_by")
    private String lockedBy;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "suppression_reason")
    private String suppressionReason;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Delivery() {
        // for JPA
    }

    private Delivery(UUID id, UUID tenantId, UUID notificationId, UUID recipientId, Channel channel,
                     int maxAttempts, int priority, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.notificationId = notificationId;
        this.recipientId = recipientId;
        this.channel = channel;
        this.maxAttempts = maxAttempts;
        this.priority = priority;
        this.attemptCount = 0;
        // The delivery id doubles as the provider idempotency key: stable for the life of the row and
        // unique without a second identifier to manage.
        this.dedupeKey = id.toString();
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** A queued delivery, ready to be claimed once {@code nextAttemptAt} arrives. */
    public static Delivery queued(UUID tenantId, UUID notificationId, UUID recipientId, Channel channel,
                                  String address, UUID templateVersionId, String subject, String body,
                                  int maxAttempts, int priority, Instant nextAttemptAt, Instant now) {
        Delivery delivery = new Delivery(UUID.randomUUID(), tenantId, notificationId, recipientId,
                channel, maxAttempts, priority, now);
        delivery.resolvedAddress = address;
        delivery.templateVersionId = templateVersionId;
        delivery.renderedSubject = subject;
        delivery.renderedBody = body;
        delivery.state = DeliveryState.PENDING;
        delivery.nextAttemptAt = nextAttemptAt;
        return delivery;
    }

    /**
     * A delivery that will never be attempted, recorded so the decision stays visible in reports rather
     * than the channel silently vanishing from the response.
     */
    public static Delivery suppressed(UUID tenantId, UUID notificationId, UUID recipientId,
                                      Channel channel, String reason, int maxAttempts, Instant now) {
        Delivery delivery = new Delivery(UUID.randomUUID(), tenantId, notificationId, recipientId,
                channel, maxAttempts, 0, now);
        delivery.state = DeliveryState.SUPPRESSED;
        delivery.suppressionReason = reason;
        delivery.nextAttemptAt = null;
        return delivery;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getNotificationId() {
        return notificationId;
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public Channel getChannel() {
        return channel;
    }

    public String getResolvedAddress() {
        return resolvedAddress;
    }

    public UUID getTemplateVersionId() {
        return templateVersionId;
    }

    public String getRenderedSubject() {
        return renderedSubject;
    }

    public String getRenderedBody() {
        return renderedBody;
    }

    public DeliveryState getState() {
        return state;
    }

    void setState(DeliveryState state) {
        this.state = state;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public void incrementAttemptCount() {
        this.attemptCount++;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public int getPriority() {
        return priority;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public void setNextAttemptAt(Instant nextAttemptAt) {
        this.nextAttemptAt = nextAttemptAt;
    }

    public String getDedupeKey() {
        return dedupeKey;
    }

    public String getLockedBy() {
        return lockedBy;
    }

    public Instant getLockedAt() {
        return lockedAt;
    }

    public void claim(String workerId, Instant now) {
        this.lockedBy = workerId;
        this.lockedAt = now;
    }

    public void releaseClaim() {
        this.lockedBy = null;
        this.lockedAt = null;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public String getSuppressionReason() {
        return suppressionReason;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public boolean isCancellable() {
        return state == DeliveryState.PENDING;
    }

    /**
     * Cancels a queued delivery.
     *
     * <p>An explicit domain method rather than a public state setter: {@code setState} stays
     * package-private so Phase 6's state machine remains the only place arbitrary transitions happen,
     * while this one legal, caller-initiated transition is expressible from the notification package.
     *
     * @throws IllegalStateException if the delivery has already left the queue
     */
    public void cancel(Instant now) {
        if (!isCancellable()) {
            throw new IllegalStateException(
                    "Delivery %s is %s and cannot be cancelled".formatted(id, state));
        }
        this.state = DeliveryState.CANCELLED;
        this.nextAttemptAt = null;
        releaseClaim();
        touch(now);
    }

    public boolean hasAttemptsRemaining() {
        return attemptCount < maxAttempts;
    }
}
