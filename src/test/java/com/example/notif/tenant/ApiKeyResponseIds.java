package com.example.notif.tenant;

import tools.jackson.databind.ObjectMapper;

/** Small test helper for pulling ids out of API-key list responses. */
public final class ApiKeyResponseIds {

    private ApiKeyResponseIds() {
    }

    public static String firstId(ObjectMapper mapper, String listJson) {
        return mapper.readTree(listJson).get(0).get("id").asString();
    }
}
