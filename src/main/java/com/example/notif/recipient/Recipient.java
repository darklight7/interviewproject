package com.example.notif.recipient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A person a tenant can notify.
 *
 * <p>The service owns recipient identity rather than accepting raw addresses on each send. That is what
 * makes opt-out, quiet hours in the recipient's own timezone, locale-aware template selection and a
 * per-recipient in-app inbox possible.
 *
 * <p>{@code externalId} is the tenant's own key for this person and is unique per tenant, not globally.
 */
@Entity
@Table(name = "recipient")
public class Recipient {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "external_id", nullable = false, updatable = false)
    private String externalId;

    private String email;

    private String phone;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "device_tokens", nullable = false)
    private List<String> deviceTokens = new ArrayList<>();

    private String locale;

    @Column(nullable = false)
    private String timezone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RecipientStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Recipient() {
        // for JPA
    }

    public Recipient(UUID id, UUID tenantId, String externalId, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.externalId = externalId;
        this.timezone = "UTC";
        this.status = RecipientStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public List<String> getDeviceTokens() {
        return deviceTokens;
    }

    public void setDeviceTokens(List<String> deviceTokens) {
        this.deviceTokens = deviceTokens == null ? new ArrayList<>() : new ArrayList<>(deviceTokens);
    }

    public String getLocale() {
        return locale;
    }

    public void setLocale(String locale) {
        this.locale = locale;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public RecipientStatus getStatus() {
        return status;
    }

    public void setStatus(RecipientStatus status) {
        this.status = status;
    }

    public boolean isActive() {
        return status == RecipientStatus.ACTIVE;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }
}
