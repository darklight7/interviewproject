package com.example.notif.tenant;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.notif.common.ApiException;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues, verifies and revokes API keys.
 *
 * <p>Key format is {@code <prefix>_<secret>}, e.g. {@code ten_live_9dQ...}. The prefix identifies the
 * row; the secret is compared against a BCrypt hash. Storing only the hash means a database dump does
 * not yield usable credentials.
 */
@Service
public class ApiKeyService {

    public static final String PLATFORM_PREFIX = "plat_live";
    public static final String TENANT_PREFIX = "ten_live";
    private static final int SECRET_BYTES = 24;
    /** Characters of the generated key retained as the indexed lookup prefix. */
    private static final int PREFIX_LENGTH = 20;

    private final ApiKeyRepository apiKeyRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public ApiKeyService(ApiKeyRepository apiKeyRepository, PasswordEncoder passwordEncoder, Clock clock) {
        this.apiKeyRepository = apiKeyRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    /**
     * Creates a key and returns it together with its one-time plaintext.
     *
     * @param tenantId the owning tenant, or null for a platform-admin key
     */
    @Transactional
    public IssuedApiKey issue(UUID tenantId, ApiKeyRole role, String label) {
        return issue(tenantId, role, label, generateSecret());
    }

    /**
     * Creates a key from a caller-supplied secret. Used by the bootstrap path so an operator can pin the
     * first platform key via configuration.
     */
    @Transactional
    public IssuedApiKey issue(UUID tenantId, ApiKeyRole role, String label, String plaintext) {
        Instant now = clock.instant();
        String prefix = prefixOf(plaintext);

        if (apiKeyRepository.findByKeyPrefix(prefix).isPresent()) {
            throw new ApiException.ConflictException("An API key with that prefix already exists");
        }

        ApiKey key = new ApiKey(UUID.randomUUID(), tenantId, prefix,
                passwordEncoder.encode(plaintext), role, label, now);
        apiKeyRepository.save(key);
        return new IssuedApiKey(key, plaintext);
    }

    /**
     * Resolves a presented key to its active record.
     *
     * <p>Returns empty for unknown, revoked or mismatched keys — the caller must not be told which,
     * since distinguishing them helps an attacker enumerate valid prefixes.
     */
    @Transactional
    public Optional<ApiKey> authenticate(String presented) {
        if (presented == null || presented.length() < PREFIX_LENGTH) {
            return Optional.empty();
        }

        Optional<ApiKey> found = apiKeyRepository.findByKeyPrefix(prefixOf(presented));
        if (found.isEmpty()) {
            return Optional.empty();
        }

        ApiKey key = found.get();
        if (!key.isActive() || !passwordEncoder.matches(presented, key.getKeyHash())) {
            return Optional.empty();
        }

        key.markUsed(clock.instant());
        return Optional.of(key);
    }

    @Transactional(readOnly = true)
    public List<ApiKey> listForTenant(UUID tenantId) {
        return apiKeyRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    @Transactional
    public void revoke(UUID tenantId, UUID keyId) {
        ApiKey key = apiKeyRepository.findByIdAndTenantId(keyId, tenantId)
                .orElseThrow(() -> ApiException.NotFoundException.of("API key", keyId));
        key.revoke();
    }

    public String generateSecret() {
        return generateSecret(TENANT_PREFIX);
    }

    public String generateSecret(String namePrefix) {
        byte[] bytes = new byte[SECRET_BYTES];
        random.nextBytes(bytes);
        return namePrefix + "_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String prefixOf(String plaintext) {
        return plaintext.substring(0, Math.min(PREFIX_LENGTH, plaintext.length()));
    }

    /** A newly issued key plus its plaintext, which is never retrievable again. */
    public record IssuedApiKey(ApiKey key, String plaintext) {
    }
}
