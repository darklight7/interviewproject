package com.example.notif.security;

import java.util.UUID;

import com.example.notif.common.ApiException;
import com.example.notif.common.TenantContext;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Resolves the tenant a request is acting on.
 *
 * <p>Controllers call this rather than accepting a tenant id from the client, which is what makes
 * cross-tenant access structurally impossible on tenant-scoped endpoints: the tenant comes from the
 * credential, never from the URL or body.
 */
@Component
public class CurrentTenant {

    public UUID id() {
        return TenantContext.current().orElseGet(() -> principal().requireTenantId());
    }

    public ApiKeyPrincipal principal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof ApiKeyPrincipal p)) {
            throw new ApiException.NotFoundException("No authenticated API key on the request");
        }
        return p;
    }
}
