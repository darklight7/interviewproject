package com.example.notif.template.dto;

import java.util.List;

import com.example.notif.common.Channel;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * @param requiredVars optional; when omitted it is derived from the placeholders in the template
 */
public record CreateTemplateRequest(
        @NotBlank
        @Size(max = 120)
        @Pattern(regexp = "^[a-zA-Z0-9][a-zA-Z0-9._-]*$",
                message = "must be alphanumeric with dots, underscores or hyphens")
        String key,

        @NotNull Channel channel,

        @Size(max = 20) String locale,

        @Size(max = 500) String subject,

        @NotBlank @Size(max = 20_000) String body,

        List<@NotBlank String> requiredVars) {
}
