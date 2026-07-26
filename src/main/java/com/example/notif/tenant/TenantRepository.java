package com.example.notif.tenant;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Tenants are the isolation root, so this is one of the few repositories where a bare
 * {@code findById} is legitimate — only platform admins reach it.
 */
public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findBySlug(String slug);

    boolean existsBySlug(String slug);

    Page<Tenant> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
