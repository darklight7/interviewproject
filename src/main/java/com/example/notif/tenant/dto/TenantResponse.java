package com.example.notif.tenant.dto;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import com.example.notif.tenant.Tenant;
import com.example.notif.tenant.TenantStatus;

public record TenantResponse(
        UUID id,
        String name,
        String slug,
        TenantStatus status,
        int rateLimitPerSec,
        int burstCapacity,
        String defaultLocale,
        boolean quietHoursEnabled,
        LocalTime quietHoursStart,
        LocalTime quietHoursEnd,
        Instant createdAt,
        Instant updatedAt) {

    public static TenantResponse from(Tenant tenant) {
        return new TenantResponse(
                tenant.getId(),
                tenant.getName(),
                tenant.getSlug(),
                tenant.getStatus(),
                tenant.getRateLimitPerSec(),
                tenant.getBurstCapacity(),
                tenant.getDefaultLocale(),
                tenant.isQuietHoursEnabled(),
                tenant.getQuietHoursStart(),
                tenant.getQuietHoursEnd(),
                tenant.getCreatedAt(),
                tenant.getUpdatedAt());
    }
}
