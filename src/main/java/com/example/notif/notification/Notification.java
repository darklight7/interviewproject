package com.example.notif.notification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.notif.common.Channel;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One send request. Fans out into one {@link com.example.notif.delivery.Delivery} per requested channel.
 *
 * <p>Its {@code status} is derived from those deliveries rather than set directly.
 */
@Entity
@Table(name = "notification")
public class Notification {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "recipient_id", nullable = false, updatable = false)
    private UUID recipientId;

    @Column(name = "template_key", nullable = false, updatable = false)
    private String templateKey;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "requested_channels", nullable = false, updatable = false)
    private String[] requestedChannels;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private Map<String, String> variables = new LinkedHashMap<>();

    @Column(nullable = false, updatable = false)
    private int priority;

    @Column(name = "scheduled_at", updatable = false)
    private Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NotificationStatus status;

    @Column(name = "idempotency_key", updatable = false)
    private String idempotencyKey;

    @Column(name = "request_hash", updatable = false)
    private String requestHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Notification() {
        // for JPA
    }

    public Notification(UUID id, UUID tenantId, UUID recipientId, String templateKey,
                        List<Channel> requestedChannels, Map<String, String> variables, int priority,
                        Instant scheduledAt, String idempotencyKey, String requestHash, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.recipientId = recipientId;
        this.templateKey = templateKey;
        this.requestedChannels = requestedChannels.stream().map(Enum::name).toArray(String[]::new);
        this.variables = variables == null ? new LinkedHashMap<>() : new LinkedHashMap<>(variables);
        this.priority = priority;
        this.scheduledAt = scheduledAt;
        this.status = NotificationStatus.PENDING;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public String getTemplateKey() {
        return templateKey;
    }

    public List<Channel> getRequestedChannels() {
        List<Channel> channels = new ArrayList<>();
        for (String name : requestedChannels) {
            channels.add(Channel.valueOf(name));
        }
        return channels;
    }

    public Map<String, String> getVariables() {
        return variables;
    }

    public int getPriority() {
        return priority;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public NotificationStatus getStatus() {
        return status;
    }

    public void setStatus(NotificationStatus status) {
        this.status = status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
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
}
