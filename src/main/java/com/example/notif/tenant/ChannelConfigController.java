package com.example.notif.tenant;

import java.util.List;

import com.example.notif.common.Channel;
import com.example.notif.security.CurrentTenant;
import com.example.notif.tenant.dto.ChannelConfigResponse;
import com.example.notif.tenant.dto.UpdateChannelConfigRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * Tenant-admin surface for channel configuration.
 *
 * <p>There is no tenant id in these paths: the tenant comes from the API key, so one tenant cannot
 * address another's configuration at all.
 */
@RestController
@RequestMapping("/api/v1/channels")
@PreAuthorize("hasRole('TENANT_ADMIN')")
@Tag(name = "Channel configuration", description = "Per-tenant channel enablement and sender identity")
public class ChannelConfigController {

    private final TenantService tenantService;
    private final CurrentTenant currentTenant;

    public ChannelConfigController(TenantService tenantService, CurrentTenant currentTenant) {
        this.tenantService = tenantService;
        this.currentTenant = currentTenant;
    }

    @GetMapping
    @Operation(summary = "List this tenant's channel configuration")
    public List<ChannelConfigResponse> list() {
        return tenantService.listChannels(currentTenant.id()).stream()
                .map(ChannelConfigResponse::from)
                .toList();
    }

    @GetMapping("/{channel}")
    @Operation(summary = "Get configuration for one channel")
    public ChannelConfigResponse get(@PathVariable Channel channel) {
        return ChannelConfigResponse.from(tenantService.getChannel(currentTenant.id(), channel));
    }

    @PutMapping("/{channel}")
    @Operation(summary = "Update configuration for one channel")
    public ChannelConfigResponse update(@PathVariable Channel channel,
                                        @Valid @RequestBody UpdateChannelConfigRequest request) {
        return ChannelConfigResponse.from(tenantService.updateChannel(
                currentTenant.id(), channel, request.enabled(), request.senderIdentity(),
                request.maxAttempts()));
    }
}
