# Build Plan — Multi-tenant Notification Service

A phase-by-phase build spec. Each phase is self-contained: it states its prerequisites, the files to
create, the behaviour to implement, and how to verify it. Run one phase at a time — say **"do phase N"**.

**Source requirement:** `Multi-tenant Notification Service.pdf` (48h limit, Spring Boot).

## Architecture decisions (locked)

| Area | Decision |
|---|---|
| Language / build | Java 21, Maven (wrapper), Spring Boot 4.1.0 |
| Datastore | Postgres 16 via docker-compose, Flyway migrations, Testcontainers in tests |
| Dispatch | DB outbox table + poller claiming with `FOR UPDATE SKIP LOCKED` + bounded per-channel thread pools |
| Auth | Hashed API keys in `X-API-Key` → Spring Security principal carrying role + tenantId |
| Roles | `PLATFORM_ADMIN` (tenants, global limits), `TENANT_ADMIN` (templates, channels, reports) |
| Channels | EMAIL, SMS, PUSH, IN_APP — simulated adapters with configurable latency + fault injection |
| Recipients | Managed `Recipient` entity with per-channel preferences, locale, timezone |
| Rate limiting | **One token bucket per tenant, shared across all channels**, capped by a platform-wide global ceiling |
| Fairness | Round-robin over tenants when claiming work from the outbox |
| Templates | Versioned per (key, channel, locale); published versions immutable; strict variable validation; preview endpoint |
| Retries | Exponential backoff with full jitter, capped; terminal failures → dead letter |
| Dedupe | Stable per-delivery `dedupe_key` sent to the provider as its idempotency key |
| Not building | Circuit breakers, outbound webhooks, UI, CI/CD, microservices, OAuth/SSO |

## Conventions (apply in every phase)

- Root package `com.example.notif`; **package-by-feature**, not package-by-layer.
- **No Lombok.** Java `record`s for DTOs and value objects; plain classes with explicit accessors for JPA
  entities. Keeps the code readable in review and avoids annotation-processor setup.
- Controllers speak DTOs only — never expose entities. Hand-written mappers, no MapStruct.
- All errors are RFC 7807 `ProblemDetail` from a single `@RestControllerAdvice`.
- **Every repository method takes `tenantId` explicitly.** No implicit global finders on tenant-scoped
  entities. Cross-tenant reads return `404`, never `403` (don't leak existence).
- Inject `java.time.Clock` everywhere time is read — never `Instant.now()` directly. This is what makes
  scheduling, backoff, and quiet-hours testable.
- Config lives under the `notif.*` prefix in typed `@ConfigurationProperties` records.
- Flyway only — `spring.jpa.hibernate.ddl-auto=validate`. One migration file per phase.
- Commit at the end of every phase with the message given in that phase.

---

## Phase 0 — Bootstrap

**Goal:** a running Spring Boot app with Postgres, Flyway, and OpenAPI, and nothing else.

1. Generate the project into the repo root (Maven is not installed; this is how we get `mvnw`):
   ```bash
   curl -s https://start.spring.io/starter.zip \
     -d type=maven-project -d javaVersion=21 -d bootVersion=4.1.0.RELEASE \
     -d groupId=com.example -d artifactId=notification-service \
     -d packageName=com.example.notif -d name=notification-service \
     -d dependencies=web,validation,security,data-jpa,postgresql,flyway,actuator,docker-compose,testcontainers \
     -o starter.zip && unzip starter.zip && rm starter.zip
   ```
   Note: Initializr's version id is `4.1.0.RELEASE` but the Maven artifact is plain `4.1.0` — the
   generated `<parent>` version must be corrected or the build cannot resolve its parent POM.
2. Add to `pom.xml`: `springdoc-openapi-starter-webmvc-ui` (3.0.x — 2.x is Boot 3 only) and `awaitility`.
   AssertJ, Mockito and JUnit Jupiter already arrive via the per-starter `-test` artifacts.
3. `compose.yaml` at the root with `postgres:16` (db `notif`, user/pass `notif`/`notif`, port 5432,
   healthcheck). The `docker-compose` starter auto-starts it on `spring-boot:run`.
4. `application.yaml`: datasource, `jpa.hibernate.ddl-auto=validate`, `open-in-view=false`, Flyway on,
   actuator health exposed, `notif.*` placeholder block.
5. `V1__baseline.sql` — empty baseline (a comment is fine) so Flyway is wired from the start.
6. `ClockConfig` exposing `Clock.systemUTC()` as a bean; `OpenApiConfig` with the API title and the
   `X-API-Key` security scheme; `.gitignore` for `target/`, `.idea/`, `*.iml`.
7. `AbstractIntegrationTest` base class: `@SpringBootTest` + `@ServiceConnection` Testcontainers
   `PostgreSQLContainer` (static, reused across classes).

**Verify:** `./mvnw test` passes (context loads against Testcontainers); `./mvnw spring-boot:run` boots
with Docker running; `/actuator/health` is UP; `/swagger-ui.html` renders.

**Commit:** `chore: bootstrap Spring Boot project with Postgres, Flyway, OpenAPI`

---

## Phase 1 — Tenancy, API keys, RBAC

**Goal:** two working roles and airtight tenant isolation. Everything later depends on this.

**Migration `V2__tenancy.sql`** — tables:
- `tenant`: id (uuid pk), name, slug (unique), status (`ACTIVE`/`SUSPENDED`), `rate_limit_per_sec` int,
  `burst_capacity` int, `quiet_hours_enabled` bool, `quiet_hours_start` time, `quiet_hours_end` time,
  created_at, updated_at
- `api_key`: id, tenant_id (nullable — null means platform-level), `key_prefix` (unique, indexed),
  `key_hash`, role, label, status, created_at, last_used_at
- `platform_settings`: single row — `global_max_rate_per_sec`, `default_tenant_rate_per_sec`,
  `default_burst_capacity`
- `channel_config`: id, tenant_id, channel, enabled, `sender_identity`, `provider_config` jsonb,
  unique(tenant_id, channel)

**Code (`tenant/`, `config/`, `common/`):**
- Entities + repositories; `TenantService` (create tenant → also seeds default `channel_config` rows for
  all four channels and issues the tenant's first API key).
- `ApiKeyService`: generate `ten_live_<random>` / `plat_live_<random>`, store BCrypt hash + the first 12
  chars as `key_prefix`, return the plaintext **once** at creation and never again.
- `ApiKeyAuthFilter` (`OncePerRequestFilter`): read `X-API-Key` → look up by prefix → verify hash →
  build `ApiKeyPrincipal(tenantId, role)` into the `SecurityContext` → set `TenantContext` ThreadLocal →
  **clear it in a `finally`**. Reject suspended tenants and revoked keys with `401`.
- `SecurityConfig`: stateless, CSRF off, `/actuator/health` + `/swagger-ui/**` + `/v3/api-docs/**` open,
  everything else authenticated, `@EnableMethodSecurity`.
- `GlobalExceptionHandler` producing `ProblemDetail` for validation (`400` with field errors),
  `NotFoundException` (`404`), `ConflictException` (`409`), `UnprocessableException` (`422`),
  `AccessDeniedException` (`403`), fallback (`500`).
- Bootstrap: on startup, if no platform key exists, create one from `notif.bootstrap.platform-api-key`
  (or generate and log it once).

**Endpoints:**
- `POST /api/v1/admin/tenants` → 201, body includes the one-time API key
- `GET /api/v1/admin/tenants`, `GET /api/v1/admin/tenants/{id}`
- `PATCH /api/v1/admin/tenants/{id}` — status, rate limits, quiet hours (rate limit clamped to the
  global ceiling; reject above it with `422`)
- `POST /api/v1/admin/tenants/{id}/api-keys`, `DELETE /api/v1/admin/tenants/{id}/api-keys/{keyId}`
- `GET|PUT /api/v1/admin/settings` — global limits
- `GET|PUT /api/v1/channels`, `PUT /api/v1/channels/{channel}` — tenant-admin scoped

**Tests:** no key → 401; revoked key → 401; tenant admin hitting `/admin/**` → 403; tenant A reading
tenant B's channel config → 404; creating a tenant seeds 4 channel configs; API key plaintext is never
returned on a subsequent GET; rate limit above the global ceiling → 422.

**Commit:** `feat: tenant management, API key auth, and role-based access control`

---

## Phase 2 — Recipients and preferences

**Goal:** the service owns recipient identity, so it can resolve addresses and honour opt-outs.

**Migration `V3__recipients.sql`:**
- `recipient`: id, tenant_id, `external_id`, email, phone, `device_tokens` jsonb (array), locale,
  timezone (IANA), status, created_at, updated_at, unique(tenant_id, external_id)
- `recipient_preference`: id, tenant_id, recipient_id, channel, `opted_out` bool,
  unique(recipient_id, channel)

**Code (`recipient/`):** entity, repository (all queries tenant-scoped), `RecipientService` with:
- `resolveAddress(recipient, channel)` → email / phone / first device token / recipient id for IN_APP;
  returns empty when the recipient has no address for that channel.
- `isOptedOut(recipientId, channel)`.
- Validation: email format, E.164 phone, timezone must parse as a `ZoneId`, locale as a `Locale` tag.

**Endpoints:** `POST /api/v1/recipients` (upsert-by-`externalId` semantics: `201` new, `200` updated),
`GET /api/v1/recipients` (paged, filter by externalId/email), `GET|PATCH|DELETE /api/v1/recipients/{id}`,
`GET|PUT /api/v1/recipients/{id}/preferences`.

**Tests:** duplicate `externalId` in the same tenant upserts; the *same* `externalId` in two tenants
creates two distinct recipients; invalid timezone → 422; address resolution per channel; opt-out
round-trips.

**Commit:** `feat: recipient management with per-channel preferences`

---

## Phase 3 — Templates and rendering

**Goal:** tenant-defined, versioned templates with strict variable substitution.

**Migration `V4__templates.sql`:**
- `template`: id, tenant_id, key, channel, locale, `current_version_id` (nullable),
  unique(tenant_id, key, channel, locale)
- `template_version`: id, template_id, version int, subject (nullable — SMS/push have none), body,
  `required_vars` jsonb, status (`DRAFT`/`PUBLISHED`/`ARCHIVED`), created_at, published_at,
  unique(template_id, version)

**Code (`template/`):**
- `TemplateRenderer` — hand-written, no external engine. Syntax: `{{variableName}}`, names matching
  `[a-zA-Z_][a-zA-Z0-9_.]*`, whitespace tolerated inside braces. Behaviour:
  - unknown placeholder not supplied in `variables` → `MissingVariableException` (→ 422, lists all missing)
  - a declared `required_var` absent → same error
  - a supplied variable not used by the template → allowed, but returned as a warning by `/preview`
  - values are HTML-escaped for the EMAIL channel, raw for the others
  - `extractVariables(body)` used at save time to auto-populate `required_vars` if the client omits them
  - literal `{{` escapable as `{{{{`
- `TemplateService`: publishing a version sets `current_version_id` and archives the previous one.
  **A `PUBLISHED` version is immutable** — edits create a new `DRAFT` version. Resolution order at send
  time: exact (key, channel, recipient locale) → (key, channel, tenant default locale) → (key, channel,
  any) → `404`.

**Endpoints:** `POST /api/v1/templates` (creates template + v1 draft), `GET /api/v1/templates` (filter by
key/channel), `GET /api/v1/templates/{key}` (all channels/locales/versions),
`POST /api/v1/templates/{key}/versions`, `POST /api/v1/templates/{key}/versions/{v}/publish`,
`POST /api/v1/templates/{key}/preview` (render with sample variables, no send),
`DELETE /api/v1/templates/{key}`.

**Tests:** render happy path; missing variable → 422 naming every missing var; unknown-placeholder
detection; HTML escaping on EMAIL and not on SMS; publishing archives the prior version; editing a
published version → 409; locale fallback chain; cross-tenant template read → 404.

**Commit:** `feat: versioned tenant templates with strict variable rendering and preview`

---

## Phase 4 — Send API, fan-out, idempotency, scheduling

**Goal:** accepting a send request writes durable outbox rows. Nothing dispatches yet.

**Migration `V5__notifications.sql`:**
- `notification`: id, tenant_id, recipient_id, `template_key`, `requested_channels` (text[]),
  `variables` jsonb, priority, `scheduled_at`, status (`PENDING`/`PARTIALLY_DELIVERED`/`DELIVERED`/
  `FAILED`/`CANCELLED`), `idempotency_key`, `request_hash`, created_at, updated_at
  — partial unique index on (tenant_id, idempotency_key) where idempotency_key is not null
- `delivery` **(the outbox)**: id, tenant_id, notification_id, channel, `resolved_address`,
  `template_version_id`, `rendered_subject`, `rendered_body`, state, `attempt_count`, `max_attempts`,
  `next_attempt_at`, `dedupe_key` (unique), `locked_by`, `locked_at`, `last_error`, `version` (optimistic
  lock), created_at, updated_at
  — indexes: partial on `(next_attempt_at) WHERE state='PENDING'`, `(tenant_id, state)`,
  `(state, locked_at)`

Delivery states: `PENDING → IN_FLIGHT → {DELIVERED | FAILED | DEAD_LETTER}`, plus `SUPPRESSED`
(opt-out or channel disabled) and `CANCELLED`. `IN_FLIGHT` returns to `PENDING` on transient failure,
rate-limit deferral, quiet-hours deferral, or reaper recovery.

**Code (`notification/`, `delivery/`):** `NotificationService.send(...)` in one transaction:
1. Resolve the recipient (unknown → 404).
2. For each requested channel: channel disabled → `SUPPRESSED` delivery (reason recorded);
   recipient opted out → `SUPPRESSED`; no address for the channel → `SUPPRESSED`.
3. Resolve the published template version for the channel + recipient locale.
4. **Render now.** Missing variables fail the *whole request* with `422` — nothing is persisted. Snapshot
   `rendered_subject`/`rendered_body` and `template_version_id` onto the delivery row (this is the audit
   record of what was actually sent).
5. Persist with `next_attempt_at = scheduled_at ?? now()`, `dedupe_key = delivery id`,
   `max_attempts` from tenant/channel config.
6. Return `202` with the notification id and the per-channel delivery ids and states.

**Idempotency:** `Idempotency-Key` header. Store `request_hash` = SHA-256 of the canonicalised body. Same
key + same hash → return the original notification with `200`. Same key + different hash → `409`. Race on
the unique index → catch and re-read.

**Endpoints:** `POST /api/v1/notifications`, `POST /api/v1/notifications/batch` (up to
`notif.api.max-batch-size`, per-item success/failure report, `207`-style body with `202` status),
`GET /api/v1/notifications` (filters: status, channel, recipientId, date range; paged),
`GET /api/v1/notifications/{id}` (with its deliveries),
`POST /api/v1/notifications/{id}/cancel` (cancels only deliveries still `PENDING`; returns what was and
wasn't cancellable).

**Tests:** fan-out creates one delivery per channel; opt-out → `SUPPRESSED` not missing; missing variable
→ 422 with nothing persisted; same idempotency key twice → one notification; same key + different body →
409; `scheduled_at` in the future sets `next_attempt_at` accordingly; cancel a pending delivery; cancel a
delivered one → reported as not cancellable.

**Commit:** `feat: notification send API with channel fan-out, idempotency, and scheduling`

---

## Phase 5 — Channel adapters

**Goal:** a pluggable provider layer that can be made to fail on demand — the foundation for proving
retries and dedupe.

**Code (`channel/`):**
```java
public interface ChannelAdapter {
    Channel channel();
    SendResult send(RenderedMessage message);   // message carries the stable dedupeKey
}
```
- `SendResult` — sealed/record with `success(providerMessageId)`, `transientFailure(code, msg)`,
  `permanentFailure(code, msg)`, `timeout()`.
- `Simulated{Email,Sms,Push,InApp}Adapter`: sleep for a configured latency range, then consult
  `FaultInjector` for the outcome. Each adapter keeps an in-memory **seen-set of dedupe keys**; a repeat
  key returns success *without* re-sending and increments a `duplicateSuppressed` counter — this is how
  the tests prove no double delivery.
- `FaultInjector`: driven by `notif.providers.<channel>.{latency-ms-min,latency-ms-max,transient-failure-rate,permanent-failure-rate}`,
  with a **scriptable test mode** (`enqueueOutcomes(TRANSIENT, TRANSIENT, SUCCESS)`) so tests are
  deterministic rather than probabilistic.
- Channel-specific validation before sending: SMS body length cap (segment into a permanent failure over
  the limit), push requires a device token, email requires a subject.
- `SimulatedInAppAdapter` genuinely persists to `in_app_message` (migration `V6__in_app.sql`:
  id, tenant_id, recipient_id, delivery_id, title, body, read_at, created_at).

**Tests:** each adapter returns success under a zero-failure config; scripted transient then success;
the same dedupe key twice results in one logical send and one suppressed duplicate; oversized SMS →
permanent failure; IN_APP writes a row.

**Commit:** `feat: pluggable channel adapters with simulated providers and fault injection`

---

## Phase 6 — Dispatch engine

**Goal:** the heart of the assignment — concurrent, bounded, restart-safe dispatch with retries and a
full audit trail.

**Migration `V7__delivery_audit.sql`:**
- `delivery_attempt` (append-only): id, delivery_id, tenant_id, `attempt_number`, started_at, finished_at,
  outcome (`SUCCESS`/`TRANSIENT_FAILURE`/`PERMANENT_FAILURE`/`RATE_LIMITED`/`TIMEOUT`),
  `provider_message_id`, error_code, error_message, `latency_ms`
- `delivery_audit_event` (append-only): id, delivery_id, tenant_id, from_state, to_state, reason, actor,
  occurred_at, metadata jsonb

**Code (`dispatch/`):**
- `DeliveryStateMachine` — the **only** place a delivery's state changes. Validates the transition against
  an allowed-edge map (illegal edge → `IllegalStateTransitionException`) and writes the
  `delivery_audit_event` in the same transaction.
- `FairDeliveryClaimer`:
  1. `SELECT DISTINCT tenant_id FROM delivery WHERE state='PENDING' AND next_attempt_at <= now()`
  2. order those tenants starting from a rotating cursor (round-robin) — **this is the fairness
     mechanism**; a tenant with 100k queued rows must not starve one with 10
  3. per tenant, claim up to `perTenantSlice` rows:
     `SELECT ... WHERE tenant_id=? AND state='PENDING' AND next_attempt_at<=now()
      ORDER BY priority DESC, next_attempt_at ASC LIMIT ? FOR UPDATE SKIP LOCKED`
  4. mark claimed rows `IN_FLIGHT` with `locked_by` (instance id) and `locked_at`
- `DispatchExecutorConfig` — one `ThreadPoolExecutor` per channel, sized from
  `notif.dispatch.pools.<channel>.{core,max,queue-capacity}`, bounded `ArrayBlockingQueue`, named threads,
  and a **rejection handler that releases the claim back to `PENDING`** (backpressure, never loss).
- `DispatchLoop` — `@Scheduled(fixedDelayString="${notif.dispatch.poll-interval-ms:200}")`, claims a
  batch, submits each delivery to its channel pool. Guard against overlapping runs.
- `DispatchWorker` — per delivery: build `RenderedMessage` (including the stable `dedupeKey`), call the
  adapter, then in one transaction write the `delivery_attempt` row, transition the state, and recompute
  the parent notification status (all delivered → `DELIVERED`; some delivered + some terminal-failed →
  `PARTIALLY_DELIVERED`; all terminal-failed → `FAILED`; `SUPPRESSED` rows ignored in that calculus).
- `RetryPolicy` — `delay = min(base * multiplier^(attempt-1), maxDelay)` with **full jitter**
  (`random(0, delay)`), config per channel. Transient/timeout → `attempt_count++`, back to `PENDING` with
  `next_attempt_at`; at `max_attempts` → `DEAD_LETTER`. Permanent → `FAILED` immediately, no retry.
- `StuckClaimReaper` — `@Scheduled`, resets `IN_FLIGHT` rows with
  `locked_at < now - notif.dispatch.claim-timeout` back to `PENDING` and audits the recovery. This is
  crash recovery; combined with the stable dedupe key it must not cause a double send.

**Threading rule:** worker threads never read `TenantContext` — they take `tenantId` from the delivery
row. The ThreadLocal is request-scoped only.

**Endpoints:** `GET /api/v1/deliveries/{id}`, `GET /api/v1/deliveries/{id}/attempts`,
`GET /api/v1/deliveries/{id}/audit`.

**Tests (integration, Testcontainers + Awaitility):** end-to-end send → `DELIVERED` on all four channels;
scripted fail-fail-succeed → exactly 3 attempt rows, final `DELIVERED`, adapter recorded **one** logical
send; exhausting attempts → `DEAD_LETTER` with the full audit chain; permanent failure → `FAILED` with
one attempt; backoff delays land inside the expected jittered bounds (fixed `Clock`); rows forced to
`IN_FLIGHT` with a stale `locked_at` are reclaimed by the reaper and still don't double-send; two
claimers running concurrently in one JVM never claim the same row; an illegal transition throws.

**Commit:** `feat: concurrent dispatch engine with fair claiming, bounded pools, retries, and audit trail`

---

## Phase 7 — Rate limiting, fairness under load, quiet hours

**Goal:** enforce per-tenant limits and prove fairness under asymmetric load.

**Code (`ratelimit/`):**
- `TokenBucket` — lazy refill against the injected `Clock`, `tryAcquire(n)`, `availableTokens()`.
  Thread-safe (compare-and-set or a short synchronized block on the bucket).
- `TenantRateLimiter` — `ConcurrentHashMap<UUID, TokenBucket>`; **one bucket per tenant shared across all
  channels** (explicit decision); rate = `min(tenant.rate_limit_per_sec, platform.global_max_rate_per_sec)`,
  capacity = `burst_capacity`. Buckets rebuild when a tenant's config changes.
- Wire into `FairDeliveryClaimer`: size each tenant's claim slice as
  `min(perTenantSlice, availableTokens(tenant))` and acquire the tokens when claiming. Shaping the claim
  is better than claiming and then bouncing rows.
- Any delivery that does hit the limiter at dispatch time (e.g. tokens consumed by a concurrent claim) is
  returned to `PENDING` with a short backoff and a `RATE_LIMITED` attempt row — **deferred, never dropped.**
- `ApiIngressRateLimitFilter` — a separate bucket per API key for request-rate abuse; `429` with
  `Retry-After`.
- Quiet hours (in `DispatchLoop`, after claiming): if the tenant has quiet hours enabled and the
  **recipient's local time** falls in the window, defer `next_attempt_at` to the window's end and audit
  the deferral. `IN_APP` is exempt (it's passive — the recipient pulls it).

**Tests:** token bucket refill and burst behaviour with a controllable `Clock`; a burst of N against a
limit of R is spread over roughly N/R seconds with **zero drops and zero dead letters**;
**fairness test** — tenant A enqueues 1000 and tenant B enqueues 10 at the same instant, and B's
deliveries all complete well before A's tail (assert B's completion time, not just ordering); ingress
limiter returns 429 + `Retry-After`; a send during quiet hours is deferred to the window end and delivered
after it, evaluated in the recipient's timezone (test with two recipients in different zones).

**Commit:** `feat: per-tenant token-bucket rate limiting, fair scheduling, and quiet hours`

---

## Phase 8 — Reporting, dead letter queue, in-app inbox

**Goal:** the tenant-admin visibility surface the brief asks for.

**Code (`reporting/`, `inapp/`):**
- `GET /api/v1/reports/summary?from&to&groupBy=channel|status|day` — counts of sent/delivered/failed/
  suppressed/pending, average attempts per delivery, average provider latency; a single aggregate SQL
  query per grouping, not in-memory folding.
- `GET /api/v1/dlq` — dead-lettered deliveries, filterable by channel and date, with the last error.
- `POST /api/v1/dlq/{deliveryId}/replay` — reset `attempt_count`, state back to `PENDING`,
  `next_attempt_at = now()`, audited with `actor = the API key`. The dedupe key is **preserved**, so a
  replay of something that actually did deliver is suppressed at the adapter.
- `POST /api/v1/dlq/replay` — bulk replay by filter, capped and reporting how many were requeued.
- `GET /api/v1/admin/stats` — platform-wide: queue depth by state, per-tenant throughput over a window,
  pool saturation (active/queued per channel executor).
- Minimal in-app inbox: `GET /api/v1/recipients/{id}/inbox` (paged, `unreadOnly` filter),
  `POST /api/v1/inbox/{messageId}/read`.

**Tests:** summary numbers match a hand-built fixture; DLQ lists only dead-lettered rows and only for the
calling tenant; replay moves a row back to `PENDING` and it delivers; replaying an already-delivered
dedupe key does not double-send; inbox pagination and mark-read; a tenant cannot read another tenant's
inbox.

**Commit:** `feat: delivery reporting, dead-letter queue with replay, and in-app inbox`

---

## Phase 9 — Test hardening and the load demo

**Goal:** make the concurrency claims demonstrable, and close test gaps.

1. Audit coverage across the core flows; fill gaps in: cross-tenant isolation for every controller,
   validation error shapes, the `SUPPRESSED` paths, notification status recomputation with mixed outcomes.
2. `scripts/demo.sh` — seeds two tenants with different rate limits, registers recipients and templates,
   then fires asymmetric load (tenant A: 2000 notifications; tenant B: 20) and polls
   `/api/v1/reports/summary` for both, printing a completion timeline. This is the visual proof of
   fairness and rate limiting for the video.
3. A load-shaped integration test asserting: no lost deliveries under a full executor queue, no duplicate
   provider sends across the whole run, and every delivery ending in a terminal state.
4. `notif.*` config review — sane defaults, all documented.

**Verify:** `./mvnw test` green; `./scripts/demo.sh` shows tenant B finishing while tenant A is still
draining.

**Commit:** `test: concurrency, isolation, and load-shape coverage plus demo script`

---

## Phase 10 — Documentation and submission artefacts

The brief requires these explicitly — do not skip.

1. **`README.md`**: what was built; architecture overview with the dispatch pipeline diagram; the data
   model; **every assumption stated explicitly** (single-node in-memory rate limiting; simulated
   providers; render-at-enqueue; opt-out produces `SUPPRESSED` rather than an error; quiet hours exempt
   IN_APP; 404-not-403 for cross-tenant); how to run; the full API reference; the testing approach;
   trade-offs and what would change for a real multi-node deployment.
2. **`CLAUDE.md`** — the agent instructions file used during development.
3. Keep the source PDF and this `build.md` committed (the brief asks for the raw files and the skills used).
4. Confirm the git history shows meaningful commits per phase, then push to
   `git@github.com:darklight7/interviewproject.git`.
5. Video notes (max 10 min): the approach, the stack rationale, the AI workflow, the testing approach.

**Commit:** `docs: README, assumptions, architecture, and submission artefacts`

---

## Verification (whole system)

```bash
./mvnw test                    # unit + Testcontainers integration (Docker must be running)
./mvnw spring-boot:run         # compose module auto-starts Postgres
open http://localhost:8080/swagger-ui.html
./scripts/demo.sh              # asymmetric load across two tenants
```

End-to-end check: run `demo.sh`, then compare `GET /api/v1/reports/summary` for both tenants — the
low-volume tenant should complete promptly despite the other's backlog. Inspect
`GET /api/v1/deliveries/{id}/audit` on a retried delivery to see the full state-transition trail, and
`/attempts` to see the backoff intervals widening.
