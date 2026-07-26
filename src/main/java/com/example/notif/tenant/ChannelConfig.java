package com.example.notif.tenant;

import java.time.Instant;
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
 * Per-tenant configuration for one channel: whether it is enabled, the sender identity to send as, and
 * how many delivery attempts to make before dead-lettering.
 */
@Entity
@Table(name = "channel_config")
public class ChannelConfig {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Channel channel;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "sender_identity")
    private String senderIdentity;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "provider_config", nullable = false)
    private String providerConfig;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ChannelConfig() {
        // for JPA
    }

    public ChannelConfig(UUID id, UUID tenantId, Channel channel, boolean enabled,
                         String senderIdentity, int maxAttempts, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.channel = channel;
        this.enabled = enabled;
        this.senderIdentity = senderIdentity;
        this.maxAttempts = maxAttempts;
        this.providerConfig = "{}";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public Channel getChannel() {
        return channel;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getSenderIdentity() {
        return senderIdentity;
    }

    public void setSenderIdentity(String senderIdentity) {
        this.senderIdentity = senderIdentity;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public String getProviderConfig() {
        return providerConfig;
    }

    public void setProviderConfig(String providerConfig) {
        this.providerConfig = providerConfig;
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
