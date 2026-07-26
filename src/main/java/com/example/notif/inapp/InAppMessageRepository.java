package com.example.notif.inapp;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InAppMessageRepository extends JpaRepository<InAppMessage, UUID> {

    Page<InAppMessage> findByTenantIdAndRecipientIdOrderByCreatedAtDesc(
            UUID tenantId, UUID recipientId, Pageable pageable);

    Page<InAppMessage> findByTenantIdAndRecipientIdAndReadAtIsNullOrderByCreatedAtDesc(
            UUID tenantId, UUID recipientId, Pageable pageable);

    Optional<InAppMessage> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<InAppMessage> findByDeliveryId(UUID deliveryId);

    long countByTenantIdAndRecipientIdAndReadAtIsNull(UUID tenantId, UUID recipientId);
}
