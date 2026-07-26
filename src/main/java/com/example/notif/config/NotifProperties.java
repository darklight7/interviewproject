package com.example.notif.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Root of the {@code notif.*} configuration tree.
 *
 * @param bootstrap first-run bootstrap settings
 */
@ConfigurationProperties(prefix = "notif")
public record NotifProperties(Bootstrap bootstrap, Api api) {

    public NotifProperties {
        if (bootstrap == null) {
            bootstrap = new Bootstrap(null);
        }
        if (api == null) {
            api = new Api(0);
        }
    }

    /**
     * @param maxBatchSize cap on items in one batch send. Bounded so a single request cannot pin a
     *                     request thread for an unbounded time; 0 falls back to the default.
     */
    public record Api(int maxBatchSize) {
        public Api {
            if (maxBatchSize <= 0) {
                maxBatchSize = 500;
            }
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
