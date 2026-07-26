package com.example.notif.tenant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * @param rateLimitPerSec null falls back to the platform default
 * @param burstCapacity   null falls back to the platform default
 */
public record CreateTenantRequest(
        @NotBlank @Size(max = 200) String name,

        @NotBlank
        @Size(min = 2, max = 80)
        @Pattern(regexp = "^[a-z0-9][a-z0-9-]*[a-z0-9]$",
                message = "must be lowercase alphanumeric with internal hyphens")
        String slug,

        @Min(1) @Max(1_000_000) Integer rateLimitPerSec,

        @Min(1) @Max(1_000_000) Integer burstCapacity,

        @Size(max = 20) String defaultLocale) {
}
