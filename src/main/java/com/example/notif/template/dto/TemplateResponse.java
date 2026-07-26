package com.example.notif.template.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.notif.common.Channel;
import com.example.notif.template.Template;
import com.example.notif.template.TemplateService;

public record TemplateResponse(
        UUID id,
        String key,
        Channel channel,
        String locale,
        boolean published,
        Integer currentVersion,
        List<TemplateVersionResponse> versions,
        Instant createdAt,
        Instant updatedAt) {

    public static TemplateResponse from(Template template) {
        return new TemplateResponse(template.getId(), template.getKey(), template.getChannel(),
                template.getLocale(), template.isPublished(), null, null,
                template.getCreatedAt(), template.getUpdatedAt());
    }

    public static TemplateResponse withVersions(TemplateService.TemplateWithVersions source) {
        Template template = source.template();
        Integer current = source.versions().stream()
                .filter(v -> v.getId().equals(template.getCurrentVersionId()))
                .map(v -> v.getVersion())
                .findFirst()
                .orElse(null);

        return new TemplateResponse(template.getId(), template.getKey(), template.getChannel(),
                template.getLocale(), template.isPublished(), current,
                source.versions().stream().map(TemplateVersionResponse::from).toList(),
                template.getCreatedAt(), template.getUpdatedAt());
    }
}
