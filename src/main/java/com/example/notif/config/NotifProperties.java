package com.example.notif.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Root of the {@code notif.*} configuration tree.
 *
 * @param bootstrap first-run bootstrap settings
 */
@ConfigurationProperties(prefix = "notif")
public record NotifProperties(Bootstrap bootstrap) {

    public NotifProperties {
        if (bootstrap == null) {
            bootstrap = new Bootstrap(null);
        }
    }

    /**
     * @param platformApiKey the platform-admin key to create on first startup. Blank or absent means one
     *                       is generated and logged once — convenient locally, but pin it in any shared
     *                       environment so restarts stay reproducible.
     */
    public record Bootstrap(String platformApiKey) {
    }
}
