package com.example.notif.tenant.dto;

import com.example.notif.tenant.TenantService;

/** Tenant creation hands back the tenant plus its first, one-time-visible API key. */
public record CreateTenantResponse(TenantResponse tenant, String apiKey, String warning) {

    private static final String WARNING =
            "Store this key now. Only its hash is persisted, so it cannot be shown again.";

    public static CreateTenantResponse from(TenantService.NewTenant created) {
        return new CreateTenantResponse(
                TenantResponse.from(created.tenant()), created.apiKeyPlaintext(), WARNING);
    }
}
