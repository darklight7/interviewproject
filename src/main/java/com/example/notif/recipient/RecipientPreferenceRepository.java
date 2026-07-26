package com.example.notif.recipient;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.notif.common.Channel;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RecipientPreferenceRepository extends JpaRepository<RecipientPreference, UUID> {

    List<RecipientPreference> findByRecipientIdAndTenantId(UUID recipientId, UUID tenantId);

    Optional<RecipientPreference> findByRecipientIdAndTenantIdAndChannel(
            UUID recipientId, UUID tenantId, Channel channel);

    boolean existsByRecipientIdAndTenantIdAndChannelAndOptedOutTrue(
            UUID recipientId, UUID tenantId, Channel channel);
}
