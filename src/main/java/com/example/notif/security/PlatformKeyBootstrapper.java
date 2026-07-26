package com.example.notif.security;

import com.example.notif.config.NotifProperties;
import com.example.notif.tenant.ApiKeyRole;
import com.example.notif.tenant.ApiKeyService;
import com.example.notif.tenant.ApiKeyStatus;
import com.example.notif.tenant.ApiKeyRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first platform-admin key on an empty database.
 *
 * <p>Without this there is no way in: every management endpoint needs a key, and the only way to mint a
 * key is to already hold one. Runs once — if any active platform key exists, it does nothing.
 */
@Component
public class PlatformKeyBootstrapper implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformKeyBootstrapper.class);

    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyService apiKeyService;
    private final NotifProperties properties;

    public PlatformKeyBootstrapper(ApiKeyRepository apiKeyRepository, ApiKeyService apiKeyService,
                                   NotifProperties properties) {
        this.apiKeyRepository = apiKeyRepository;
        this.apiKeyService = apiKeyService;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (apiKeyRepository.existsByRoleAndStatus(ApiKeyRole.PLATFORM_ADMIN, ApiKeyStatus.ACTIVE)) {
            return;
        }

        String configured = properties.bootstrap().platformApiKey();
        boolean generated = configured == null || configured.isBlank();
        String plaintext = generated
                ? apiKeyService.generateSecret(ApiKeyService.PLATFORM_PREFIX)
                : configured.trim();

        apiKeyService.issue(null, ApiKeyRole.PLATFORM_ADMIN, "Bootstrap platform admin key", plaintext);

        if (generated) {
            log.warn("""

                    ============================================================
                    Generated bootstrap platform-admin API key (shown once):

                        {}

                    Set notif.bootstrap.platform-api-key to pin it across restarts.
                    ============================================================""", plaintext);
        } else {
            log.info("Created bootstrap platform-admin API key from configuration");
        }
    }
}
