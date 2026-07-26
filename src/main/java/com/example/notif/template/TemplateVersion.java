package com.example.notif.template;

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
 * One immutable revision of a template's content.
 *
 * <p>A {@code PUBLISHED} version is never edited in place: sends snapshot the version id they rendered
 * from, so mutating published content would rewrite history and destroy the audit answer to "what did we
 * actually send in March?". Edits create a new {@code DRAFT} instead.
 */
@Entity
@Table(name = "template_version")
public class TemplateVersion {

    @Id
    private UUID id;

    @Column(name = "template_id", nullable = false, updatable = false)
    private UUID templateId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = false)
    private int version;

    private String subject;

    @Column(nullable = false)
    private String body;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "required_vars", nullable = false)
    private List<String> requiredVars = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TemplateVersionStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected TemplateVersion() {
        // for JPA
    }

    public TemplateVersion(UUID id, UUID templateId, UUID tenantId, int version, String subject,
                           String body, List<String> requiredVars, Instant now) {
        this.id = id;
        this.templateId = templateId;
        this.tenantId = tenantId;
        this.version = version;
        this.subject = subject;
        this.body = body;
        this.requiredVars = requiredVars == null ? new ArrayList<>() : new ArrayList<>(requiredVars);
        this.status = TemplateVersionStatus.DRAFT;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTemplateId() {
        return templateId;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public int getVersion() {
        return version;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public List<String> getRequiredVars() {
        return requiredVars;
    }

    public TemplateVersionStatus getStatus() {
        return status;
    }

    public boolean isDraft() {
        return status == TemplateVersionStatus.DRAFT;
    }

    public boolean isPublished() {
        return status == TemplateVersionStatus.PUBLISHED;
    }

    public void publish(Instant now) {
        this.status = TemplateVersionStatus.PUBLISHED;
        this.publishedAt = now;
    }

    public void archive() {
        this.status = TemplateVersionStatus.ARCHIVED;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }
}
