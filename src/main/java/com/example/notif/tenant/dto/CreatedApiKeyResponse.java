package com.example.notif.tenant.dto;

import com.example.notif.tenant.ApiKey;

/**
 * Returned only at creation time.
 *
 * @param apiKey the plaintext secret — store it now, it cannot be retrieved again
 */
public record CreatedApiKeyResponse(ApiKeyResponse key, String apiKey, String warning) {

    private static final String WARNING =
            "Store this key now. Only its hash is persisted, so it cannot be shown again.";

    public static CreatedApiKeyResponse of(ApiKey key, String plaintext) {
        return new CreatedApiKeyResponse(ApiKeyResponse.from(key), plaintext, WARNING);
    }
}
