package com.example.notif.recipient;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every finder is tenant-scoped. There is deliberately no {@code findById(UUID)} in use: an id alone
 * must never be enough to read another tenant's recipient.
 */
public interface RecipientRepository extends JpaRepository<Recipient, UUID> {

    Optional<Recipient> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Recipient> findByTenantIdAndExternalId(UUID tenantId, String externalId);

    Page<Recipient> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    /**
     * Email is matched case-insensitively. The parameter must already be lower-cased by the caller:
     * wrapping a possibly-null bind parameter in {@code LOWER(...)} makes Postgres infer {@code bytea}
     * for the null and fail with "function lower(bytea) does not exist".
     */
    @Query("""
            SELECT r FROM Recipient r
            WHERE r.tenantId = :tenantId
              AND (:externalId IS NULL OR r.externalId = :externalId)
              AND (:emailLower IS NULL OR LOWER(r.email) = :emailLower)
            ORDER BY r.createdAt DESC
            """)
    Page<Recipient> search(@Param("tenantId") UUID tenantId,
                           @Param("externalId") String externalId,
                           @Param("emailLower") String emailLower,
                           Pageable pageable);
}
