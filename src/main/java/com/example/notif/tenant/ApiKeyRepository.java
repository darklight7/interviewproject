package com.example.notif.tenant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {

    /** Lookup path for authentication: the prefix is unique and indexed. */
    Optional<ApiKey> findByKeyPrefix(String keyPrefix);

    List<ApiKey> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    /** Tenant-scoped so a key can never be revoked from under another tenant. */
    Optional<ApiKey> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByRoleAndStatus(ApiKeyRole role, ApiKeyStatus status);
}
