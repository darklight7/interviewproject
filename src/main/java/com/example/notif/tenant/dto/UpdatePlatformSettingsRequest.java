package com.example.notif.tenant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record UpdatePlatformSettingsRequest(
        @Min(1) @Max(1_000_000) Integer globalMaxRatePerSec,
        @Min(1) @Max(1_000_000) Integer defaultTenantRatePerSec,
        @Min(1) @Max(1_000_000) Integer defaultBurstCapacity) {
}
