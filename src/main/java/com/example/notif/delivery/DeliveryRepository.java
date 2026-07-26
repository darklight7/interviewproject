package com.example.notif.delivery;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.notif.common.Channel;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    List<Delivery> findByNotificationIdOrderByChannelAsc(UUID notificationId);

    Optional<Delivery> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Delivery> findByTenantIdAndState(UUID tenantId, DeliveryState state);

    Page<Delivery> findByTenantIdAndStateOrderByUpdatedAtDesc(
            UUID tenantId, DeliveryState state, Pageable pageable);

    long countByTenantIdAndState(UUID tenantId, DeliveryState state);

    long countByNotificationIdAndStateIn(UUID notificationId, List<DeliveryState> states);

    List<Delivery> findByTenantIdAndChannelAndState(UUID tenantId, Channel channel, DeliveryState state);

    @Query("SELECT COUNT(d) FROM Delivery d WHERE d.state = :state")
    long countByState(@Param("state") DeliveryState state);
}
