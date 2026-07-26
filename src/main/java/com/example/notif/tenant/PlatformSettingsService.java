package com.example.notif.tenant;

import java.time.Clock;

import com.example.notif.common.ApiException;
import com.example.notif.tenant.dto.UpdatePlatformSettingsRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformSettingsService {

    private final PlatformSettingsRepository repository;
    private final Clock clock;

    public PlatformSettingsService(PlatformSettingsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PlatformSettings get() {
        return repository.findById(PlatformSettings.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Platform settings row is missing; V2__tenancy.sql should have seeded it"));
    }

    @Transactional
    public PlatformSettings update(UpdatePlatformSettingsRequest request) {
        PlatformSettings settings = get();

        if (request.globalMaxRatePerSec() != null) {
            settings.setGlobalMaxRatePerSec(request.globalMaxRatePerSec());
        }
        if (request.defaultTenantRatePerSec() != null) {
            settings.setDefaultTenantRatePerSec(request.defaultTenantRatePerSec());
        }
        if (request.defaultBurstCapacity() != null) {
            settings.setDefaultBurstCapacity(request.defaultBurstCapacity());
        }

        if (settings.getDefaultTenantRatePerSec() > settings.getGlobalMaxRatePerSec()) {
            throw new ApiException.UnprocessableException(
                    "defaultTenantRatePerSec cannot exceed globalMaxRatePerSec");
        }

        settings.touch(clock.instant());
        return settings;
    }
}
