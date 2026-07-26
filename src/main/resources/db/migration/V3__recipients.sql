-- Phase 2: recipients and their per-channel delivery preferences.

CREATE TABLE recipient (
    id            UUID         PRIMARY KEY,
    tenant_id     UUID         NOT NULL,
    external_id   VARCHAR(200) NOT NULL,
    email         VARCHAR(320),
    phone         VARCHAR(20),
    device_tokens JSONB        NOT NULL DEFAULT '[]'::jsonb,
    locale        VARCHAR(20),
    timezone      VARCHAR(60)  NOT NULL DEFAULT 'UTC',
    status        VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_recipient_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id) ON DELETE CASCADE,
    -- The tenant's own identifier for this person is unique within the tenant, never globally:
    -- two tenants may legitimately both call someone "user-42".
    CONSTRAINT uq_recipient_tenant_external UNIQUE (tenant_id, external_id),
    CONSTRAINT ck_recipient_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_recipient_tenant ON recipient (tenant_id);
CREATE INDEX idx_recipient_tenant_email ON recipient (tenant_id, email);

CREATE TABLE recipient_preference (
    id           UUID        PRIMARY KEY,
    tenant_id    UUID        NOT NULL,
    recipient_id UUID        NOT NULL,
    channel      VARCHAR(20) NOT NULL,
    opted_out    BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_recipient_preference_tenant FOREIGN KEY (tenant_id)
        REFERENCES tenant (id) ON DELETE CASCADE,
    CONSTRAINT fk_recipient_preference_recipient FOREIGN KEY (recipient_id)
        REFERENCES recipient (id) ON DELETE CASCADE,
    CONSTRAINT uq_recipient_preference UNIQUE (recipient_id, channel),
    CONSTRAINT ck_recipient_preference_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'IN_APP'))
);

CREATE INDEX idx_recipient_preference_recipient ON recipient_preference (recipient_id);
