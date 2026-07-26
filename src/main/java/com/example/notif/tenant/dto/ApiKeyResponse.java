package com.example.notif.tenant.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.notif.tenant.ApiKey;
import com.example.notif.tenant.ApiKeyRole;
import com.example.notif.tenant.ApiKeyStatus;

/**
 * An API key as returned by list endpoints.
 *
 * <p>Carries the prefix only — never the secret. The plaintext is available exactly once, from
 * {@link CreatedApiKeyResponse} at creation time.
 */
public record ApiKeyResponse(
        UUID id,
        UUID tenantId,
        String keyPrefix,
        ApiKeyRole role,
        String label,
        ApiKeyStatus status,
        Instant createdAt,
        Instant lastUsedAt) {

    public static ApiKeyResponse from(ApiKey key) {
        return new ApiKeyResponse(
                key.getId(),
                key.getTenantId(),
                key.getKeyPrefix(),
                key.getRole(),
                key.getLabel(),
                key.getStatus(),
                key.getCreatedAt(),
                key.getLastUsedAt());
    }
}
