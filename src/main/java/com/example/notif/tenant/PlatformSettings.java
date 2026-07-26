package com.example.notif.tenant;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Platform-wide limits, managed by the platform admin. Always exactly one row (id = 1), seeded by
 * migration {@code V2__tenancy.sql} and constrained to a singleton by the database.
 */
@Entity
@Table(name = "platform_settings")
public class PlatformSettings {

    public static final short SINGLETON_ID = 1;

    @Id
    private Short id;

    @Column(name = "global_max_rate_per_sec", nullable = false)
    private int globalMaxRatePerSec;

    @Column(name = "default_tenant_rate_per_sec", nullable = false)
    private int defaultTenantRatePerSec;

    @Column(name = "default_burst_capacity", nullable = false)
    private int defaultBurstCapacity;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PlatformSettings() {
        // for JPA
    }

    public Short getId() {
        return id;
    }

    public int getGlobalMaxRatePerSec() {
        return globalMaxRatePerSec;
    }

    public void setGlobalMaxRatePerSec(int globalMaxRatePerSec) {
        this.globalMaxRatePerSec = globalMaxRatePerSec;
    }

    public int getDefaultTenantRatePerSec() {
        return defaultTenantRatePerSec;
    }

    public void setDefaultTenantRatePerSec(int defaultTenantRatePerSec) {
        this.defaultTenantRatePerSec = defaultTenantRatePerSec;
    }

    public int getDefaultBurstCapacity() {
        return defaultBurstCapacity;
    }

    public void setDefaultBurstCapacity(int defaultBurstCapacity) {
        this.defaultBurstCapacity = defaultBurstCapacity;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }
}
