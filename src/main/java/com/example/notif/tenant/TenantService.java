package com.example.notif.tenant;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import com.example.notif.common.ApiException;
import com.example.notif.common.Channel;
import com.example.notif.tenant.dto.CreateTenantRequest;
import com.example.notif.tenant.dto.UpdateTenantRequest;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantService {

    /** Default retry ceiling for a newly created tenant's channels. */
    private static final int DEFAULT_MAX_ATTEMPTS = 5;

    private final TenantRepository tenantRepository;
    private final ChannelConfigRepository channelConfigRepository;
    private final PlatformSettingsService platformSettingsService;
    private final ApiKeyService apiKeyService;
    private final Clock clock;

    public TenantService(TenantRepository tenantRepository,
                         ChannelConfigRepository channelConfigRepository,
                         PlatformSettingsService platformSettingsService,
                         ApiKeyService apiKeyService,
                         Clock clock) {
        this.tenantRepository = tenantRepository;
        this.channelConfigRepository = channelConfigRepository;
        this.platformSettingsService = platformSettingsService;
        this.apiKeyService = apiKeyService;
        this.clock = clock;
    }

    /**
     * Creates a tenant, seeds a {@link ChannelConfig} for every channel, and issues the tenant's first
     * API key. Seeding all four channels up front means a tenant admin can immediately enable or
     * configure any channel without a create-vs-update distinction in the API.
     */
    @Transactional
    public NewTenant create(CreateTenantRequest request) {
        if (tenantRepository.existsBySlug(request.slug())) {
            throw new ApiException.ConflictException(
                    "A tenant with slug '%s' already exists".formatted(request.slug()));
        }

        PlatformSettings settings = platformSettingsService.get();
        int rateLimit = request.rateLimitPerSec() != null
                ? request.rateLimitPerSec()
                : settings.getDefaultTenantRatePerSec();
        int burst = request.burstCapacity() != null
                ? request.burstCapacity()
                : settings.getDefaultBurstCapacity();

        requireWithinGlobalCeiling(rateLimit, settings);

        Instant now = clock.instant();
        Tenant tenant = new Tenant(UUID.randomUUID(), request.name(), request.slug(), rateLimit, burst,
                request.defaultLocale() == null ? "en-US" : request.defaultLocale(), now);
        tenantRepository.save(tenant);

        for (Channel channel : Channel.values()) {
            channelConfigRepository.save(new ChannelConfig(UUID.randomUUID(), tenant.getId(), channel,
                    true, defaultSenderIdentity(channel, tenant.getSlug()), DEFAULT_MAX_ATTEMPTS, now));
        }

        ApiKeyService.IssuedApiKey issued = apiKeyService.issue(tenant.getId(), ApiKeyRole.TENANT_ADMIN,
                "Initial tenant admin key");

        return new NewTenant(tenant, issued.plaintext());
    }

    @Transactional(readOnly = true)
    public Page<Tenant> list(Pageable pageable) {
        return tenantRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    public Tenant get(UUID tenantId) {
        return tenantRepository.findById(tenantId)
                .orElseThrow(() -> ApiException.NotFoundException.of("Tenant", tenantId));
    }

    @Transactional
    public Tenant update(UUID tenantId, UpdateTenantRequest request) {
        Tenant tenant = get(tenantId);
        PlatformSettings settings = platformSettingsService.get();

        if (request.name() != null) {
            tenant.setName(request.name());
        }
        if (request.status() != null) {
            tenant.setStatus(request.status());
        }
        if (request.defaultLocale() != null) {
            tenant.setDefaultLocale(request.defaultLocale());
        }
        if (request.rateLimitPerSec() != null) {
            requireWithinGlobalCeiling(request.rateLimitPerSec(), settings);
            tenant.setRateLimitPerSec(request.rateLimitPerSec());
        }
        if (request.burstCapacity() != null) {
            tenant.setBurstCapacity(request.burstCapacity());
        }
        if (request.quietHoursEnabled() != null) {
            applyQuietHours(tenant, request);
        }

        tenant.touch(clock.instant());
        return tenant;
    }

    @Transactional(readOnly = true)
    public List<ChannelConfig> listChannels(UUID tenantId) {
        return channelConfigRepository.findByTenantIdOrderByChannel(tenantId);
    }

    @Transactional(readOnly = true)
    public ChannelConfig getChannel(UUID tenantId, Channel channel) {
        return channelConfigRepository.findByTenantIdAndChannel(tenantId, channel)
                .orElseThrow(() -> ApiException.NotFoundException.of("Channel configuration", channel));
    }

    @Transactional
    public ChannelConfig updateChannel(UUID tenantId, Channel channel, Boolean enabled,
                                       String senderIdentity, Integer maxAttempts) {
        ChannelConfig config = getChannel(tenantId, channel);
        if (enabled != null) {
            config.setEnabled(enabled);
        }
        if (senderIdentity != null) {
            config.setSenderIdentity(senderIdentity);
        }
        if (maxAttempts != null) {
            if (maxAttempts < 1 || maxAttempts > 20) {
                throw new ApiException.UnprocessableException("maxAttempts must be between 1 and 20");
            }
            config.setMaxAttempts(maxAttempts);
        }
        config.touch(clock.instant());
        return config;
    }

    private void applyQuietHours(Tenant tenant, UpdateTenantRequest request) {
        if (!request.quietHoursEnabled()) {
            tenant.setQuietHours(false, null, null);
            return;
        }

        LocalTime start = request.quietHoursStart() != null
                ? request.quietHoursStart() : tenant.getQuietHoursStart();
        LocalTime end = request.quietHoursEnd() != null
                ? request.quietHoursEnd() : tenant.getQuietHoursEnd();

        if (start == null || end == null) {
            throw new ApiException.UnprocessableException(
                    "quietHoursStart and quietHoursEnd are required when quiet hours are enabled");
        }
        if (start.equals(end)) {
            throw new ApiException.UnprocessableException(
                    "quietHoursStart and quietHoursEnd must differ");
        }
        tenant.setQuietHours(true, start, end);
    }

    /**
     * A tenant may never be granted a rate above the platform ceiling. Rejecting at write time keeps the
     * invariant visible in the API instead of silently clamping at dispatch time.
     */
    private void requireWithinGlobalCeiling(int rateLimitPerSec, PlatformSettings settings) {
        if (rateLimitPerSec > settings.getGlobalMaxRatePerSec()) {
            throw new ApiException.UnprocessableException(
                    "rateLimitPerSec %d exceeds the platform global maximum of %d"
                            .formatted(rateLimitPerSec, settings.getGlobalMaxRatePerSec()));
        }
    }

    private static String defaultSenderIdentity(Channel channel, String slug) {
        return switch (channel) {
            case EMAIL -> "no-reply@%s.example.com".formatted(slug);
            case SMS -> "+10000000000";
            case PUSH -> "%s-app".formatted(slug);
            case IN_APP -> null;
        };
    }

    /** A created tenant plus the one-time plaintext of its first API key. */
    public record NewTenant(Tenant tenant, String apiKeyPlaintext) {
    }
}
