package com.example.notif.recipient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import com.example.notif.common.ApiException;
import com.example.notif.common.Channel;
import com.example.notif.recipient.dto.UpsertRecipientRequest;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecipientService {

    private final RecipientRepository recipientRepository;
    private final RecipientPreferenceRepository preferenceRepository;
    private final Clock clock;

    public RecipientService(RecipientRepository recipientRepository,
                            RecipientPreferenceRepository preferenceRepository,
                            Clock clock) {
        this.recipientRepository = recipientRepository;
        this.preferenceRepository = preferenceRepository;
        this.clock = clock;
    }

    /**
     * Creates or updates a recipient keyed by the tenant's own {@code externalId}.
     *
     * <p>Upsert rather than strict create: callers sync recipients from their own user store, and making
     * them track whether they have registered someone before is friction with no upside.
     */
    @Transactional
    public UpsertResult upsert(UUID tenantId, UpsertRecipientRequest request) {
        validate(request);

        Optional<Recipient> existing =
                recipientRepository.findByTenantIdAndExternalId(tenantId, request.externalId());
        Instant now = clock.instant();

        Recipient recipient = existing.orElseGet(
                () -> new Recipient(UUID.randomUUID(), tenantId, request.externalId(), now));

        apply(recipient, request, existing.isPresent());
        recipient.touch(now);
        recipientRepository.save(recipient);

        return new UpsertResult(recipient, existing.isEmpty());
    }

    @Transactional(readOnly = true)
    public Recipient get(UUID tenantId, UUID recipientId) {
        return recipientRepository.findByIdAndTenantId(recipientId, tenantId)
                .orElseThrow(() -> ApiException.NotFoundException.of("Recipient", recipientId));
    }

    @Transactional(readOnly = true)
    public Page<Recipient> search(UUID tenantId, String externalId, String email, Pageable pageable) {
        if (externalId == null && email == null) {
            return recipientRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
        }
        String emailLower = email == null ? null : email.toLowerCase(Locale.ROOT);
        return recipientRepository.search(tenantId, externalId, emailLower, pageable);
    }

    @Transactional
    public Recipient update(UUID tenantId, UUID recipientId, UpsertRecipientRequest request) {
        Recipient recipient = get(tenantId, recipientId);
        validate(request);
        apply(recipient, request, true);
        recipient.touch(clock.instant());
        return recipient;
    }

    @Transactional
    public void delete(UUID tenantId, UUID recipientId) {
        Recipient recipient = get(tenantId, recipientId);
        recipientRepository.delete(recipient);
    }

    @Transactional(readOnly = true)
    public List<RecipientPreference> listPreferences(UUID tenantId, UUID recipientId) {
        get(tenantId, recipientId);
        return preferenceRepository.findByRecipientIdAndTenantId(recipientId, tenantId);
    }

    @Transactional
    public RecipientPreference setPreference(UUID tenantId, UUID recipientId, Channel channel,
                                             boolean optedOut) {
        get(tenantId, recipientId);
        Instant now = clock.instant();

        RecipientPreference preference = preferenceRepository
                .findByRecipientIdAndTenantIdAndChannel(recipientId, tenantId, channel)
                .orElseGet(() -> new RecipientPreference(
                        UUID.randomUUID(), tenantId, recipientId, channel, optedOut, now));

        preference.setOptedOut(optedOut);
        preference.touch(now);
        return preferenceRepository.save(preference);
    }

    /**
     * Whether this recipient has opted out of a channel. No row means opted in.
     */
    @Transactional(readOnly = true)
    public boolean isOptedOut(UUID tenantId, UUID recipientId, Channel channel) {
        return preferenceRepository
                .existsByRecipientIdAndTenantIdAndChannelAndOptedOutTrue(recipientId, tenantId, channel);
    }

    /**
     * The destination to send to on a channel, or empty when the recipient has no address for it.
     *
     * <p>An empty result is not an error: Phase 4 turns it into a {@code SUPPRESSED} delivery so the
     * outcome stays visible in reports instead of failing the whole send.
     */
    public Optional<String> resolveAddress(Recipient recipient, Channel channel) {
        return switch (channel) {
            case EMAIL -> blankToEmpty(recipient.getEmail());
            case SMS -> blankToEmpty(recipient.getPhone());
            // First registered token wins. Fanning out to every device is a product decision this
            // service does not make for the tenant.
            case PUSH -> recipient.getDeviceTokens().stream().filter(t -> !t.isBlank()).findFirst();
            // In-app has no external address: the message is stored against the recipient itself.
            case IN_APP -> Optional.of(recipient.getId().toString());
        };
    }

    /** The recipient's timezone, used for quiet-hours evaluation in Phase 7. */
    public ZoneId zoneOf(Recipient recipient) {
        try {
            return ZoneId.of(recipient.getTimezone());
        } catch (RuntimeException ex) {
            // Defensive: validation rejects bad zones on write, so this only fires if a row predates
            // that rule or was written out of band.
            return ZoneId.of("UTC");
        }
    }

    private void apply(Recipient recipient, UpsertRecipientRequest request, boolean partial) {
        if (request.email() != null || !partial) {
            recipient.setEmail(request.email());
        }
        if (request.phone() != null || !partial) {
            recipient.setPhone(request.phone());
        }
        if (request.deviceTokens() != null || !partial) {
            recipient.setDeviceTokens(request.deviceTokens());
        }
        if (request.locale() != null || !partial) {
            recipient.setLocale(request.locale());
        }
        if (request.timezone() != null) {
            recipient.setTimezone(request.timezone());
        }
        if (request.status() != null) {
            recipient.setStatus(request.status());
        }
    }

    private void validate(UpsertRecipientRequest request) {
        if (request.timezone() != null && !isValidZone(request.timezone())) {
            throw new ApiException.UnprocessableException(
                    "timezone '%s' is not a valid IANA zone id".formatted(request.timezone()));
        }
        if (request.locale() != null && !isValidLocale(request.locale())) {
            throw new ApiException.UnprocessableException(
                    "locale '%s' is not a valid BCP 47 language tag".formatted(request.locale()));
        }
    }

    private static boolean isValidZone(String zone) {
        try {
            ZoneId.of(zone);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static boolean isValidLocale(String tag) {
        // Locale.forLanguageTag silently yields an undetermined locale for junk rather than throwing,
        // so check the parsed result rather than trusting the call to fail.
        Locale locale = Locale.forLanguageTag(tag);
        return !locale.getLanguage().isEmpty();
    }

    private static Optional<String> blankToEmpty(String value) {
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value);
    }

    /** @param created true when this call inserted the recipient, false when it updated one */
    public record UpsertResult(Recipient recipient, boolean created) {
    }
}
