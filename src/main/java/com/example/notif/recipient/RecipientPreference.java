package com.example.notif.recipient;

import java.time.Instant;
import java.util.UUID;

import com.example.notif.common.Channel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A recipient's opt-out state for one channel.
 *
 * <p>Absence of a row means opted in — the common case stays cheap, and a tenant that never touches
 * preferences pays nothing.
 */
@Entity
@Table(name = "recipient_preference")
public class RecipientPreference {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "recipient_id", nullable = false, updatable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Channel channel;

    @Column(name = "opted_out", nullable = false)
    private boolean optedOut;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RecipientPreference() {
        // for JPA
    }

    public RecipientPreference(UUID id, UUID tenantId, UUID recipientId, Channel channel,
                               boolean optedOut, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.recipientId = recipientId;
        this.channel = channel;
        this.optedOut = optedOut;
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

    public Channel getChannel() {
        return channel;
    }

    public boolean isOptedOut() {
        return optedOut;
    }

    public void setOptedOut(boolean optedOut) {
        this.optedOut = optedOut;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }
}
