package com.example.notif.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.example.notif.common.ApiException;
import com.example.notif.config.NotifProperties;
import com.example.notif.notification.dto.BatchSendRequest;
import com.example.notif.notification.dto.BatchSendResponse;
import com.example.notif.notification.dto.NotificationResponse;
import com.example.notif.notification.dto.SendNotificationRequest;
import com.example.notif.template.TemplateVariableException;

import org.springframework.stereotype.Service;

/**
 * Sends many notifications in one call.
 *
 * <p>Deliberately not transactional as a whole: each item commits independently (via
 * {@code REQUIRES_NEW} on {@link NotificationService#send}), so one caller mistake in item 7 does not
 * discard the 999 valid items around it.
 */
@Service
public class BatchSendService {

    private final NotificationService notificationService;
    private final NotifProperties properties;

    public BatchSendService(NotificationService notificationService, NotifProperties properties) {
        this.notificationService = notificationService;
        this.properties = properties;
    }

    public BatchSendResponse send(UUID tenantId, BatchSendRequest request) {
        int max = properties.api().maxBatchSize();
        if (request.notifications().size() > max) {
            throw new ApiException.UnprocessableException(
                    "Batch of %d exceeds the maximum of %d".formatted(request.notifications().size(), max));
        }

        List<BatchSendResponse.Item> results = new ArrayList<>();
        int accepted = 0;

        for (int i = 0; i < request.notifications().size(); i++) {
            SendNotificationRequest item = request.notifications().get(i);
            try {
                // Batch items carry no idempotency key: the header applies to the batch call, and
                // reusing it per item would collapse them all into one notification.
                NotificationService.SendResult result = notificationService.send(tenantId, item, null);
                results.add(BatchSendResponse.Item.ok(i,
                        NotificationResponse.from(result.notification(), result.deliveries())));
                accepted++;
            } catch (TemplateVariableException ex) {
                results.add(BatchSendResponse.Item.failed(i, ex.getMessage(), ex.getMissingVariables()));
            } catch (ApiException ex) {
                results.add(BatchSendResponse.Item.failed(i, ex.getMessage(), null));
            }
        }

        return new BatchSendResponse(request.notifications().size(), accepted,
                request.notifications().size() - accepted, results);
    }
}
