package com.example.notif.template;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, UUID> {

    List<TemplateVersion> findByTemplateIdOrderByVersionDesc(UUID templateId);

    Optional<TemplateVersion> findByTemplateIdAndVersion(UUID templateId, int version);

    Optional<TemplateVersion> findTopByTemplateIdOrderByVersionDesc(UUID templateId);

    /** Tenant-scoped: Phase 4 resolves a delivery's snapshotted version without joining back. */
    Optional<TemplateVersion> findByIdAndTenantId(UUID id, UUID tenantId);
}
