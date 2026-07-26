package com.example.notif.template;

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
 * A template's identity: one per (tenant, key, channel, locale).
 *
 * <p>Content lives in {@link TemplateVersion}. {@code currentVersionId} points at the published version
 * that sends resolve to; it is null until the first version is published.
 */
@Entity
@Table(name = "template")
public class Template {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "template_key", nullable = false, updatable = false)
    private String key;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Channel channel;

    @Column(nullable = false, updatable = false)
    private String locale;

    @Column(name = "current_version_id")
    private UUID currentVersionId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Template() {
        // for JPA
    }

    public Template(UUID id, UUID tenantId, String key, Channel channel, String locale, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.key = key;
        this.channel = channel;
        this.locale = locale;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getKey() {
        return key;
    }

    public Channel getChannel() {
        return channel;
    }

    public String getLocale() {
        return locale;
    }

    public UUID getCurrentVersionId() {
        return currentVersionId;
    }

    public void setCurrentVersionId(UUID currentVersionId) {
        this.currentVersionId = currentVersionId;
    }

    public boolean isPublished() {
        return currentVersionId != null;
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
