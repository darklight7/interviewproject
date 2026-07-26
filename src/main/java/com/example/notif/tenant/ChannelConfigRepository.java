package com.example.notif.tenant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.notif.common.Channel;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelConfigRepository extends JpaRepository<ChannelConfig, UUID> {

    List<ChannelConfig> findByTenantIdOrderByChannel(UUID tenantId);

    Optional<ChannelConfig> findByTenantIdAndChannel(UUID tenantId, Channel channel);
}
