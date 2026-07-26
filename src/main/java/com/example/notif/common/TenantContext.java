package com.example.notif.common;

import java.util.Optional;
import java.util.UUID;

/**
 * Holds the tenant of the request currently being served.
 *
 * <p>Request-scoped only. Dispatch worker threads must never read this — they take the tenant from the
 * delivery row they are processing. A worker inheriting a request's tenant would be a cross-tenant leak
 * waiting to happen, so the authentication filter always clears the value in a {@code finally} block.
 */
public final class TenantContext {

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(UUID tenantId) {
        CURRENT.set(tenantId);
    }

    public static Optional<UUID> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /**
     * @throws IllegalStateException if called outside a tenant-scoped request
     */
    public static UUID require() {
        UUID tenantId = CURRENT.get();
        if (tenantId == null) {
            throw new IllegalStateException("No tenant bound to the current thread");
        }
        return tenantId;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
