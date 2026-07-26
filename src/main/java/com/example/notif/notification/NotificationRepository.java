package com.example.notif.notification;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Filtered listing goes through {@link NotificationSpecifications} rather than a static JPQL query with
 * {@code :param IS NULL OR ...} guards. Postgres cannot infer a type for a null bind that only appears
 * inside {@code IS NULL}, and fails the whole statement with "could not determine data type of
 * parameter". Specifications emit only the predicates actually requested, so no null is ever bound.
 */
public interface NotificationRepository
        extends JpaRepository<Notification, UUID>, JpaSpecificationExecutor<Notification> {

    Optional<Notification> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Notification> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
}
