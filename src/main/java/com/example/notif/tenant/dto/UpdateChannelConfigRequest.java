package com.example.notif.tenant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateChannelConfigRequest(
        Boolean enabled,
        @Size(max = 200) String senderIdentity,
        @Min(1) @Max(20) Integer maxAttempts) {
}
