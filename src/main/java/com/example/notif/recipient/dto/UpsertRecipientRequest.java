package com.example.notif.recipient.dto;

import java.util.List;

import com.example.notif.recipient.RecipientStatus;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * @param externalId  the tenant's own identifier for this person; unique within the tenant
 * @param phone       E.164 format, e.g. {@code +14155550123}
 * @param timezone    IANA zone id, used to evaluate quiet hours in the recipient's local time
 */
public record UpsertRecipientRequest(
        @NotBlank @Size(max = 200) String externalId,

        @Email @Size(max = 320) String email,

        @Pattern(regexp = "^\\+[1-9]\\d{6,14}$", message = "must be an E.164 phone number")
        String phone,

        List<@NotBlank @Size(max = 512) String> deviceTokens,

        @Size(max = 20) String locale,

        @Size(max = 60) String timezone,

        RecipientStatus status) {
}
