package com.example.notif.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes the system clock as a bean.
 *
 * <p>Nothing in this service may call {@code Instant.now()} directly. Scheduled sends, retry backoff and
 * quiet-hours windows are all time-dependent, and tests need to control time to assert on them
 * deterministically. Injecting a {@link Clock} everywhere is what makes that possible.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
