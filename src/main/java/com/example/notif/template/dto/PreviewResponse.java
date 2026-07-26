package com.example.notif.template.dto;

import java.util.List;

import com.example.notif.template.TemplateService;

/**
 * @param unusedVariables supplied but not referenced by the template — a warning, not an error, since
 *                        callers commonly pass one shared variable map to several templates
 */
public record PreviewResponse(int version, String subject, String body, List<String> unusedVariables) {

    public static PreviewResponse from(TemplateService.PreviewResult result) {
        return new PreviewResponse(
                result.version().getVersion(),
                result.subject(),
                result.body(),
                result.unusedVariables());
    }
}
