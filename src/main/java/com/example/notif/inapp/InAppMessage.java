package com.example.notif.inapp;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A message sitting in a recipient's in-app inbox.
 *
 * <p>Unique per delivery, so a retried delivery cannot stack duplicates in the inbox.
 */
@Entity
@Table(name = "in_app_message")
public class InAppMessage {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "recipient_id", nullable = false, updatable = false)
    private UUID recipientId;

    @Column(name = "delivery_id", nullable = false, updatable = false)
    private UUID deliveryId;

    private String title;

    @Column(nullable = false)
    private String body;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected InAppMessage() {
        // for JPA
    }

    public InAppMessage(UUID id, UUID tenantId, UUID recipientId, UUID deliveryId, String title,
                        String body, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.recipientId = recipientId;
        this.deliveryId = deliveryId;
        this.title = title;
        this.body = body;
        this.createdAt = now;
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

    public UUID getDeliveryId() {
        return deliveryId;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public boolean isRead() {
        return readAt != null;
    }

    public void markRead(Instant now) {
        if (readAt == null) {
            this.readAt = now;
        }
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
