package com.example.notif.recipient;

import java.util.List;
import java.util.UUID;

import com.example.notif.recipient.dto.PreferenceResponse;
import com.example.notif.recipient.dto.RecipientResponse;
import com.example.notif.recipient.dto.UpdatePreferenceRequest;
import com.example.notif.recipient.dto.UpsertRecipientRequest;
import com.example.notif.security.CurrentTenant;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/recipients")
@PreAuthorize("hasRole('TENANT_ADMIN')")
@Tag(name = "Recipients", description = "Recipient identity and per-channel delivery preferences")
public class RecipientController {

    private final RecipientService recipientService;
    private final CurrentTenant currentTenant;

    public RecipientController(RecipientService recipientService, CurrentTenant currentTenant) {
        this.recipientService = recipientService;
        this.currentTenant = currentTenant;
    }

    @PostMapping
    @Operation(summary = "Register or update a recipient",
            description = "Upsert keyed by externalId: 201 when created, 200 when an existing "
                    + "recipient was updated.")
    public ResponseEntity<RecipientResponse> upsert(@Valid @RequestBody UpsertRecipientRequest request) {
        RecipientService.UpsertResult result = recipientService.upsert(currentTenant.id(), request);
        return ResponseEntity
                .status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(RecipientResponse.from(result.recipient()));
    }

    @GetMapping
    @Operation(summary = "List recipients, optionally filtered by externalId or email")
    public Page<RecipientResponse> list(@RequestParam(required = false) String externalId,
                                        @RequestParam(required = false) String email,
                                        @PageableDefault(size = 20) Pageable pageable) {
        return recipientService.search(currentTenant.id(), externalId, email, pageable)
                .map(RecipientResponse::from);
    }

    @GetMapping("/{recipientId}")
    @Operation(summary = "Get a recipient")
    public RecipientResponse get(@PathVariable UUID recipientId) {
        return RecipientResponse.from(recipientService.get(currentTenant.id(), recipientId));
    }

    @PatchMapping("/{recipientId}")
    @Operation(summary = "Update a recipient")
    public RecipientResponse update(@PathVariable UUID recipientId,
                                    @Valid @RequestBody UpsertRecipientRequest request) {
        return RecipientResponse.from(
                recipientService.update(currentTenant.id(), recipientId, request));
    }

    @DeleteMapping("/{recipientId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a recipient")
    public void delete(@PathVariable UUID recipientId) {
        recipientService.delete(currentTenant.id(), recipientId);
    }

    @GetMapping("/{recipientId}/preferences")
    @Operation(summary = "List a recipient's channel preferences",
            description = "Only channels with an explicit preference are listed; absence means opted in.")
    public List<PreferenceResponse> getPreferences(@PathVariable UUID recipientId) {
        return recipientService.listPreferences(currentTenant.id(), recipientId).stream()
                .map(PreferenceResponse::from)
                .toList();
    }

    @PutMapping("/{recipientId}/preferences")
    @Operation(summary = "Set a recipient's opt-out state for one channel")
    public PreferenceResponse setPreference(@PathVariable UUID recipientId,
                                            @Valid @RequestBody UpdatePreferenceRequest request) {
        return PreferenceResponse.from(recipientService.setPreference(
                currentTenant.id(), recipientId, request.channel(), request.optedOut()));
    }
}
