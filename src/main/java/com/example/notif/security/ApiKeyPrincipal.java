package com.example.notif.security;

import java.util.UUID;

import com.example.notif.tenant.ApiKeyRole;

/**
 * The authenticated caller.
 *
 * @param tenantId null for a platform-admin key, which is not scoped to any tenant
 */
public record ApiKeyPrincipal(UUID apiKeyId, UUID tenantId, ApiKeyRole role, String keyPrefix) {

    public boolean isPlatformAdmin() {
        return role == ApiKeyRole.PLATFORM_ADMIN;
    }

    /**
     * @throws IllegalStateException if this is a platform key, which has no tenant
     */
    public UUID requireTenantId() {
        if (tenantId == null) {
            throw new IllegalStateException("Platform-admin keys are not scoped to a tenant");
        }
        return tenantId;
    }
}
