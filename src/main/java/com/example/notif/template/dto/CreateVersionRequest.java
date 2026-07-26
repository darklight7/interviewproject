package com.example.notif.template.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateVersionRequest(
        @Size(max = 500) String subject,
        @NotBlank @Size(max = 20_000) String body,
        List<@NotBlank String> requiredVars) {
}
