package com.example.notif.template.dto;

import com.example.notif.template.TemplateService;

public record TemplateWithVersionResponse(TemplateResponse template, TemplateVersionResponse version) {

    public static TemplateWithVersionResponse from(TemplateService.TemplateWithVersion source) {
        return new TemplateWithVersionResponse(
                TemplateResponse.from(source.template()),
                TemplateVersionResponse.from(source.version()));
    }
}
