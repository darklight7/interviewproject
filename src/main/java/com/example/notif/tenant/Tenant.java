package com.example.notif.tenant;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "tenant")
public class Tenant {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TenantStatus status;

    @Column(name = "rate_limit_per_sec", nullable = false)
    private int rateLimitPerSec;

    @Column(name = "burst_capacity", nullable = false)
    private int burstCapacity;

    @Column(name = "default_locale", nullable = false)
    private String defaultLocale;

    @Column(name = "quiet_hours_enabled", nullable = false)
    private boolean quietHoursEnabled;

    @Column(name = "quiet_hours_start")
    private LocalTime quietHoursStart;

    @Column(name = "quiet_hours_end")
    private LocalTime quietHoursEnd;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Tenant() {
        // for JPA
    }

    public Tenant(UUID id, String name, String slug, int rateLimitPerSec, int burstCapacity,
                  String defaultLocale, Instant now) {
        this.id = id;
        this.name = name;
        this.slug = slug;
        this.status = TenantStatus.ACTIVE;
        this.rateLimitPerSec = rateLimitPerSec;
        this.burstCapacity = burstCapacity;
        this.defaultLocale = defaultLocale;
        this.quietHoursEnabled = false;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public TenantStatus getStatus() {
        return status;
    }

    public void setStatus(TenantStatus status) {
        this.status = status;
    }

    public boolean isActive() {
        return status == TenantStatus.ACTIVE;
    }

    public int getRateLimitPerSec() {
        return rateLimitPerSec;
    }

    public void setRateLimitPerSec(int rateLimitPerSec) {
        this.rateLimitPerSec = rateLimitPerSec;
    }

    public int getBurstCapacity() {
        return burstCapacity;
    }

    public void setBurstCapacity(int burstCapacity) {
        this.burstCapacity = burstCapacity;
    }

    public String getDefaultLocale() {
        return defaultLocale;
    }

    public void setDefaultLocale(String defaultLocale) {
        this.defaultLocale = defaultLocale;
    }

    public boolean isQuietHoursEnabled() {
        return quietHoursEnabled;
    }

    public LocalTime getQuietHoursStart() {
        return quietHoursStart;
    }

    public LocalTime getQuietHoursEnd() {
        return quietHoursEnd;
    }

    /** Enabling quiet hours requires both bounds; the database enforces the same rule. */
    public void setQuietHours(boolean enabled, LocalTime start, LocalTime end) {
        this.quietHoursEnabled = enabled;
        this.quietHoursStart = start;
        this.quietHoursEnd = end;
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
