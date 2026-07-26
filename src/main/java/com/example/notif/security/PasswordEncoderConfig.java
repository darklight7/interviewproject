package com.example.notif.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * The password encoder lives apart from {@link SecurityConfig} on purpose.
 *
 * <p>{@code SecurityConfig} injects {@link ApiKeyAuthFilter}, which needs {@code ApiKeyService}, which
 * needs the encoder. Declaring the encoder inside {@code SecurityConfig} would close that loop into a
 * circular bean dependency.
 */
@Configuration
public class PasswordEncoderConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Strength 10 rather than the default 12: every authenticated request pays this cost, and the
        // stored secret is 24 random bytes rather than a human-chosen password.
        return new BCryptPasswordEncoder(10);
    }
}
