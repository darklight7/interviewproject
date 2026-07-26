package com.example.notif.tenant;

/**
 * The two roles from the requirement.
 *
 * <p>{@code PLATFORM_ADMIN} manages tenants and global limits and is not scoped to a tenant.
 * {@code TENANT_ADMIN} manages one tenant's templates, channel configuration and delivery reports.
 */
public enum ApiKeyRole {
    PLATFORM_ADMIN,
    TENANT_ADMIN;

    /** Spring Security authority name, i.e. the {@code ROLE_} prefixed form. */
    public String authority() {
        return "ROLE_" + name();
    }
}
