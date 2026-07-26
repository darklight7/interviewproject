-- Phase 1: tenancy, API keys, platform settings and per-tenant channel configuration.

CREATE TABLE tenant (
    id                  UUID         PRIMARY KEY,
    name                VARCHAR(200) NOT NULL,
    slug                VARCHAR(80)  NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    rate_limit_per_sec  INTEGER      NOT NULL,
    burst_capacity      INTEGER      NOT NULL,
    default_locale      VARCHAR(20)  NOT NULL DEFAULT 'en-US',
    quiet_hours_enabled BOOLEAN      NOT NULL DEFAULT FALSE,
    quiet_hours_start   TIME,
    quiet_hours_end     TIME,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_tenant_slug UNIQUE (slug),
    CONSTRAINT ck_tenant_status CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    CONSTRAINT ck_tenant_rate_limit CHECK (rate_limit_per_sec > 0),
    CONSTRAINT ck_tenant_burst CHECK (burst_capacity > 0),
    -- Quiet hours are only meaningful when both bounds are present.
    CONSTRAINT ck_tenant_quiet_hours CHECK (
        quiet_hours_enabled = FALSE
            OR (quiet_hours_start IS NOT NULL AND quiet_hours_end IS NOT NULL)
    )
);

-- A null tenant_id marks a platform-level key: it is not scoped to any tenant.
CREATE TABLE api_key (
    id           UUID         PRIMARY KEY,
    tenant_id    UUID,
    key_prefix   VARCHAR(24)  NOT NULL,
    key_hash     VARCHAR(120) NOT NULL,
    role         VARCHAR(30)  NOT NULL,
    label        VARCHAR(120) NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    last_used_at TIMESTAMPTZ,
    CONSTRAINT fk_api_key_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id) ON DELETE CASCADE,
    CONSTRAINT uq_api_key_prefix UNIQUE (key_prefix),
    CONSTRAINT ck_api_key_role CHECK (role IN ('PLATFORM_ADMIN', 'TENANT_ADMIN')),
    CONSTRAINT ck_api_key_status CHECK (status IN ('ACTIVE', 'REVOKED')),
    -- A tenant-admin key must belong to a tenant; a platform-admin key must not.
    CONSTRAINT ck_api_key_scope CHECK (
        (role = 'PLATFORM_ADMIN' AND tenant_id IS NULL)
            OR (role = 'TENANT_ADMIN' AND tenant_id IS NOT NULL)
    )
);

CREATE INDEX idx_api_key_tenant ON api_key (tenant_id);

-- Single-row table holding platform-wide limits managed by the platform admin.
CREATE TABLE platform_settings (
    id                         SMALLINT    PRIMARY KEY,
    global_max_rate_per_sec    INTEGER     NOT NULL,
    default_tenant_rate_per_sec INTEGER    NOT NULL,
    default_burst_capacity     INTEGER     NOT NULL,
    updated_at                 TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_platform_settings_singleton CHECK (id = 1),
    CONSTRAINT ck_platform_settings_rates CHECK (
        global_max_rate_per_sec > 0
            AND default_tenant_rate_per_sec > 0
            AND default_burst_capacity > 0
    )
);

INSERT INTO platform_settings (id, global_max_rate_per_sec, default_tenant_rate_per_sec,
                               default_burst_capacity, updated_at)
VALUES (1, 5000, 100, 200, now());

CREATE TABLE channel_config (
    id              UUID         PRIMARY KEY,
    tenant_id       UUID         NOT NULL,
    channel         VARCHAR(20)  NOT NULL,
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    sender_identity VARCHAR(200),
    max_attempts    INTEGER      NOT NULL DEFAULT 5,
    provider_config JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_channel_config_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id) ON DELETE CASCADE,
    CONSTRAINT uq_channel_config_tenant_channel UNIQUE (tenant_id, channel),
    CONSTRAINT ck_channel_config_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'IN_APP')),
    CONSTRAINT ck_channel_config_max_attempts CHECK (max_attempts BETWEEN 1 AND 20)
);
