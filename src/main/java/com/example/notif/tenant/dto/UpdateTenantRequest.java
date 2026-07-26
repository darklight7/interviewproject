package com.example.notif.tenant.dto;

import java.time.LocalTime;

import com.example.notif.tenant.TenantStatus;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Partial update: every field is optional and null means "leave unchanged". */
public record UpdateTenantRequest(
        @Size(max = 200) String name,
        TenantStatus status,
        @Min(1) @Max(1_000_000) Integer rateLimitPerSec,
        @Min(1) @Max(1_000_000) Integer burstCapacity,
        @Size(max = 20) String defaultLocale,
        Boolean quietHoursEnabled,
        LocalTime quietHoursStart,
        LocalTime quietHoursEnd) {
}
