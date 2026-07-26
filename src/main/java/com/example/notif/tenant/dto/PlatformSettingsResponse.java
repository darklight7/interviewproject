package com.example.notif.tenant.dto;

import java.time.Instant;

import com.example.notif.tenant.PlatformSettings;

public record PlatformSettingsResponse(
        int globalMaxRatePerSec,
        int defaultTenantRatePerSec,
        int defaultBurstCapacity,
        Instant updatedAt) {

    public static PlatformSettingsResponse from(PlatformSettings settings) {
        return new PlatformSettingsResponse(
                settings.getGlobalMaxRatePerSec(),
                settings.getDefaultTenantRatePerSec(),
                settings.getDefaultBurstCapacity(),
                settings.getUpdatedAt());
    }
}
