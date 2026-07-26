package com.example.notif.tenant;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * An API credential.
 *
 * <p>Only a BCrypt hash of the secret is stored — the plaintext is shown once at creation and is
 * unrecoverable afterwards. {@code keyPrefix} is the non-secret leading portion, indexed so a presented
 * key can be located with one lookup instead of hashing against every row.
 *
 * <p>A null {@code tenantId} marks a platform-level key.
 */
@Entity
@Table(name = "api_key")
public class ApiKey {

    @Id
    private UUID id;

    @Column(name = "tenant_id")
    private UUID tenantId;

    @Column(name = "key_prefix", nullable = false, updatable = false)
    private String keyPrefix;

    @Column(name = "key_hash", nullable = false, updatable = false)
    private String keyHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApiKeyRole role;

    @Column(nullable = false)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApiKeyStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    protected ApiKey() {
        // for JPA
    }

    public ApiKey(UUID id, UUID tenantId, String keyPrefix, String keyHash, ApiKeyRole role,
                  String label, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.keyPrefix = keyPrefix;
        this.keyHash = keyHash;
        this.role = role;
        this.label = label;
        this.status = ApiKeyStatus.ACTIVE;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public String getKeyHash() {
        return keyHash;
    }

    public ApiKeyRole getRole() {
        return role;
    }

    public String getLabel() {
        return label;
    }

    public ApiKeyStatus getStatus() {
        return status;
    }

    public boolean isActive() {
        return status == ApiKeyStatus.ACTIVE;
    }

    public void revoke() {
        this.status = ApiKeyStatus.REVOKED;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public void markUsed(Instant now) {
        this.lastUsedAt = now;
    }
}
