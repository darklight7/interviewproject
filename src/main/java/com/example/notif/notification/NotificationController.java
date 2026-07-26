package com.example.notif.notification;

import java.time.Instant;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.notification.dto.BatchSendRequest;
import com.example.notif.notification.dto.BatchSendResponse;
import com.example.notif.notification.dto.CancelResponse;
import com.example.notif.notification.dto.NotificationResponse;
import com.example.notif.notification.dto.SendNotificationRequest;
import com.example.notif.security.CurrentTenant;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("hasRole('TENANT_ADMIN')")
@Tag(name = "Notifications", description = "Send notifications and inspect their delivery status")
public class NotificationController {

    private final NotificationService notificationService;
    private final BatchSendService batchSendService;
    private final CurrentTenant currentTenant;

    public NotificationController(NotificationService notificationService,
                                  BatchSendService batchSendService,
                                  CurrentTenant currentTenant) {
        this.notificationService = notificationService;
        this.batchSendService = batchSendService;
        this.currentTenant = currentTenant;
    }

    @PostMapping
    @Operation(summary = "Send a notification",
            description = """
                    Accepts the request and queues one delivery per channel; dispatch happens
                    asynchronously. Returns 202 when queued, or 200 when an Idempotency-Key replays an
                    earlier identical request. Channels that cannot be delivered (opted out, disabled,
                    no address) are recorded as SUPPRESSED rather than dropped.""")
    public ResponseEntity<NotificationResponse> send(
            @Valid @RequestBody SendNotificationRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {

        NotificationService.SendResult result =
                notificationService.send(currentTenant.id(), request, normalise(idempotencyKey));

        return ResponseEntity
                .status(result.idempotentReplay() ? HttpStatus.OK : HttpStatus.ACCEPTED)
                .body(NotificationResponse.from(result.notification(), result.deliveries()));
    }

    @PostMapping("/batch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Send many notifications in one call",
            description = "Items are independent: a rejected item does not roll back its siblings. "
                    + "Each item reports its own outcome.")
    public BatchSendResponse sendBatch(@Valid @RequestBody BatchSendRequest request) {
        return batchSendService.send(currentTenant.id(), request);
    }

    @GetMapping
    @Operation(summary = "List notifications with filters")
    public Page<NotificationResponse> list(
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(required = false) UUID recipientId,
            @RequestParam(required = false) Channel channel,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20) Pageable pageable) {

        return notificationService
                .search(currentTenant.id(), status, recipientId, channel, from, to, pageable)
                .map(n -> NotificationResponse.from(n, notificationService.deliveriesOf(n.getId())));
    }

    @GetMapping("/{notificationId}")
    @Operation(summary = "Get a notification with its per-channel deliveries")
    public NotificationResponse get(@PathVariable UUID notificationId) {
        NotificationService.SendResult result =
                notificationService.get(currentTenant.id(), notificationId);
        return NotificationResponse.from(result.notification(), result.deliveries());
    }

    @PostMapping("/{notificationId}/cancel")
    @Operation(summary = "Cancel deliveries that have not been dispatched yet",
            description = "Reports per channel what was cancelled and what was already beyond recall.")
    public CancelResponse cancel(@PathVariable UUID notificationId) {
        return notificationService.cancel(currentTenant.id(), notificationId);
    }

    private static String normalise(String idempotencyKey) {
        return idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey.trim();
    }
}
