# CLAUDE.md

Guidance for AI agents working in this repository.

## What this is

A multi-tenant notification service built for a 48-hour take-home assignment
(`Multi-tenant Notification Service.pdf`). It dispatches notifications across four channels
(EMAIL, SMS, PUSH, IN_APP) for many tenants concurrently, with tenant-defined templates, per-tenant
rate limiting and fairness, retries with backoff, and a persisted audit trail of every delivery state
transition.

**`build.md` is the authoritative build spec.** It is divided into numbered phases. Work one phase at a
time, only when the user asks for it ("do phase N"). Do not run ahead into later phases.

## Stack

Java 21 · Spring Boot 4.1 · Maven (use `./mvnw`, Maven is not installed globally) · Postgres 16 ·
Flyway · Spring Data JPA · Spring Security · springdoc-openapi · JUnit 5 · Testcontainers · Awaitility.

### Spring Boot 4 gotchas

Boot 4 renamed things relative to the Boot 3 idioms you may have memorised. Check before assuming:

- The web starter is `spring-boot-starter-webmvc`, **not** `spring-boot-starter-web`.
- Test dependencies are per-starter (`spring-boot-starter-webmvc-test`, `-data-jpa-test`,
  `-security-test`, …) rather than one `spring-boot-starter-test`.
- Testcontainers Postgres lives in `org.testcontainers.postgresql.PostgreSQLContainer` and the artifact
  is `testcontainers-postgresql`.
- Jackson 3 (`tools.jackson.*`) replaces Jackson 2 (`com.fasterxml.jackson.*`).

When an API is uncertain, verify with a compile rather than guessing.

## Commands

```bash
./mvnw test                    # unit + integration (needs Docker for Testcontainers)
./mvnw spring-boot:run         # boots app; spring-boot-docker-compose auto-starts Postgres
./mvnw -q compile              # fast syntax check
```

## Conventions

These are load-bearing — several are what the assignment is actually grading.

- Root package `com.example.notif`, **package-by-feature** (`tenant/`, `recipient/`, `template/`,
  `notification/`, `delivery/`, `dispatch/`, `channel/`, `ratelimit/`, `reporting/`), not by layer.
- **No Lombok.** `record`s for DTOs; plain classes with explicit accessors for JPA entities.
- Controllers accept and return DTOs only. Never expose an entity. Mappers are hand-written.
- Errors are RFC 7807 `ProblemDetail`, produced by the single `@RestControllerAdvice` in `common/`.
  Do not throw raw `ResponseStatusException` from services.
- **Tenant isolation is the top correctness concern.** Every repository method on a tenant-scoped entity
  takes `tenantId` explicitly — no `findById(id)` that could cross tenants. A cross-tenant read returns
  **404, not 403**, so existence is never leaked. Every new controller needs a cross-tenant test.
- **Always inject `java.time.Clock`**; never call `Instant.now()`/`LocalDate.now()` directly. Scheduling,
  retry backoff, and quiet hours are only testable because of this.
- Config goes under the `notif.*` prefix in typed `@ConfigurationProperties` records.
- Schema changes are Flyway migrations only — `spring.jpa.hibernate.ddl-auto=validate`. Never edit an
  already-applied migration; add a new one.
- `TenantContext` is a request-scoped `ThreadLocal`. Dispatch worker threads **must not** read it; they
  take `tenantId` from the delivery row. Always clear it in a `finally`.

## Testing

- Integration tests extend the shared Testcontainers base class so the Postgres container is reused.
- Determinism comes from two seams: the injectable `Clock`, and the scriptable `FaultInjector` in the
  simulated channel adapters. **Never write a test that depends on a random failure rate or on
  `Thread.sleep` racing the dispatcher** — script the outcomes and use Awaitility for async assertions.
- Every phase in `build.md` lists its required tests. Treat that list as the minimum, not the target.

## Working agreement

- Commit at the end of each phase using the commit message given in that phase of `build.md`.
- Document assumptions in `README.md` as you make them — the assignment grades this explicitly.
- If a phase's spec turns out to be wrong or impossible, say so and propose the fix rather than silently
  diverging from `build.md`; then update `build.md` so it stays the source of truth.
