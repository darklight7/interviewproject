package com.example.notif.template.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.notif.template.TemplateVersion;
import com.example.notif.template.TemplateVersionStatus;

public record TemplateVersionResponse(
        UUID id,
        int version,
        String subject,
        String body,
        List<String> requiredVars,
        TemplateVersionStatus status,
        Instant createdAt,
        Instant publishedAt) {

    public static TemplateVersionResponse from(TemplateVersion version) {
        return new TemplateVersionResponse(
                version.getId(),
                version.getVersion(),
                version.getSubject(),
                version.getBody(),
                List.copyOf(version.getRequiredVars()),
                version.getStatus(),
                version.getCreatedAt(),
                version.getPublishedAt());
    }
}
