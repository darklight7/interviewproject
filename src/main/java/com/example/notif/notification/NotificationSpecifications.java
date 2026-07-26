package com.example.notif.notification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.delivery.Delivery;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;

/**
 * Predicates for the notification listing endpoint. Only the filters the caller actually supplied are
 * added, so no null ever reaches the database as an untyped bind parameter.
 */
public final class NotificationSpecifications {

    private NotificationSpecifications() {
    }

    public static Specification<Notification> filter(UUID tenantId, NotificationStatus status,
                                                     UUID recipientId, Channel channel,
                                                     Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (recipientId != null) {
                predicates.add(cb.equal(root.get("recipientId"), recipientId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            if (channel != null && query != null) {
                // Match on the delivery rows that were actually created, not on the requested-channel
                // array: a channel the caller asked for may have been suppressed.
                Subquery<UUID> subquery = query.subquery(UUID.class);
                var delivery = subquery.from(Delivery.class);
                subquery.select(delivery.get("id"))
                        .where(cb.and(
                                cb.equal(delivery.get("notificationId"), root.get("id")),
                                cb.equal(delivery.get("channel"), channel)));
                predicates.add(cb.exists(subquery));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
