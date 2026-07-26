package com.example.notif.tenant;

import java.util.List;
import java.util.UUID;

import com.example.notif.tenant.dto.ApiKeyResponse;
import com.example.notif.tenant.dto.CreateTenantRequest;
import com.example.notif.tenant.dto.CreateTenantResponse;
import com.example.notif.tenant.dto.CreatedApiKeyResponse;
import com.example.notif.tenant.dto.PlatformSettingsResponse;
import com.example.notif.tenant.dto.TenantResponse;
import com.example.notif.tenant.dto.UpdatePlatformSettingsRequest;
import com.example.notif.tenant.dto.UpdateTenantRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * Platform-admin surface: tenant lifecycle, per-tenant API keys, and global limits.
 *
 * <p>The whole {@code /api/v1/admin/**} tree additionally requires {@code ROLE_PLATFORM_ADMIN} in
 * {@link com.example.notif.security.SecurityConfig}; the method annotations here make the requirement
 * visible at the endpoint and keep it enforced if the URL ever moves.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform admin", description = "Tenant management and global limits")
public class PlatformAdminController {

    private final TenantService tenantService;
    private final PlatformSettingsService platformSettingsService;
    private final ApiKeyService apiKeyService;

    public PlatformAdminController(TenantService tenantService,
                                   PlatformSettingsService platformSettingsService,
                                   ApiKeyService apiKeyService) {
        this.tenantService = tenantService;
        this.platformSettingsService = platformSettingsService;
        this.apiKeyService = apiKeyService;
    }

    @PostMapping("/tenants")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a tenant",
            description = "Seeds channel configuration for all four channels and returns the tenant's "
                    + "first API key. The key plaintext is shown only in this response.")
    public CreateTenantResponse createTenant(@Valid @RequestBody CreateTenantRequest request) {
        return CreateTenantResponse.from(tenantService.create(request));
    }

    @GetMapping("/tenants")
    @Operation(summary = "List tenants")
    public Page<TenantResponse> listTenants(@PageableDefault(size = 20) Pageable pageable) {
        return tenantService.list(pageable).map(TenantResponse::from);
    }

    @GetMapping("/tenants/{tenantId}")
    @Operation(summary = "Get a tenant")
    public TenantResponse getTenant(@PathVariable UUID tenantId) {
        return TenantResponse.from(tenantService.get(tenantId));
    }

    @PatchMapping("/tenants/{tenantId}")
    @Operation(summary = "Update a tenant",
            description = "Partial update of status, rate limits, default locale and quiet hours. "
                    + "A rate limit above the platform ceiling is rejected with 422.")
    public TenantResponse updateTenant(@PathVariable UUID tenantId,
                                       @Valid @RequestBody UpdateTenantRequest request) {
        return TenantResponse.from(tenantService.update(tenantId, request));
    }

    @GetMapping("/tenants/{tenantId}/api-keys")
    @Operation(summary = "List a tenant's API keys (prefixes only)")
    public List<ApiKeyResponse> listApiKeys(@PathVariable UUID tenantId) {
        tenantService.get(tenantId);
        return apiKeyService.listForTenant(tenantId).stream().map(ApiKeyResponse::from).toList();
    }

    @PostMapping("/tenants/{tenantId}/api-keys")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue an additional API key for a tenant")
    public CreatedApiKeyResponse createApiKey(@PathVariable UUID tenantId,
                                              @RequestParam(defaultValue = "Tenant admin key")
                                              String label) {
        tenantService.get(tenantId);
        ApiKeyService.IssuedApiKey issued =
                apiKeyService.issue(tenantId, ApiKeyRole.TENANT_ADMIN, label);
        return CreatedApiKeyResponse.of(issued.key(), issued.plaintext());
    }

    @DeleteMapping("/tenants/{tenantId}/api-keys/{keyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoke an API key")
    public void revokeApiKey(@PathVariable UUID tenantId, @PathVariable UUID keyId) {
        tenantService.get(tenantId);
        apiKeyService.revoke(tenantId, keyId);
    }

    @GetMapping("/settings")
    @Operation(summary = "Get global platform limits")
    public PlatformSettingsResponse getSettings() {
        return PlatformSettingsResponse.from(platformSettingsService.get());
    }

    @PutMapping("/settings")
    @Operation(summary = "Update global platform limits")
    public PlatformSettingsResponse updateSettings(
            @Valid @RequestBody UpdatePlatformSettingsRequest request) {
        return PlatformSettingsResponse.from(platformSettingsService.update(request));
    }
}
