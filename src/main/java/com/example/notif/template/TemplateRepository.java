package com.example.notif.template;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.notif.common.Channel;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TemplateRepository extends JpaRepository<Template, UUID> {

    Optional<Template> findByTenantIdAndKeyAndChannelAndLocale(
            UUID tenantId, String key, Channel channel, String locale);

    /** Locale-agnostic lookup, used as the last step of the resolution fallback chain. */
    List<Template> findByTenantIdAndKeyAndChannel(UUID tenantId, String key, Channel channel);

    List<Template> findByTenantIdAndKeyOrderByChannelAscLocaleAsc(UUID tenantId, String key);

    List<Template> findByTenantIdOrderByKeyAscChannelAsc(UUID tenantId);

    List<Template> findByTenantIdAndChannelOrderByKeyAsc(UUID tenantId, Channel channel);

    Optional<Template> findByIdAndTenantId(UUID id, UUID tenantId);
}
