package com.example.notif;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Shared Postgres container for tests.
 *
 * <p>Declared as a bean so Spring's test-context cache keeps one container alive across every test class
 * that imports this configuration, rather than starting a fresh one per class. The image is pinned to the
 * same major version used in {@code compose.yaml} so tests exercise the real dialect — the dispatch engine
 * depends on {@code FOR UPDATE SKIP LOCKED}, which no in-memory database provides.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:16"));
    }
}
