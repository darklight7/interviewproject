-- Phase 3: tenant-defined templates, versioned per (key, channel, locale).

CREATE TABLE template (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL,
    template_key       VARCHAR(120) NOT NULL,
    channel            VARCHAR(20)  NOT NULL,
    locale             VARCHAR(20)  NOT NULL,
    current_version_id UUID,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_template_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id) ON DELETE CASCADE,
    CONSTRAINT uq_template_identity UNIQUE (tenant_id, template_key, channel, locale),
    CONSTRAINT ck_template_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'IN_APP'))
);

CREATE INDEX idx_template_tenant_key ON template (tenant_id, template_key);

-- tenant_id is denormalised onto the version so Phase 4 can resolve a delivery's snapshotted
-- template version tenant-scoped, without a join back through template.
CREATE TABLE template_version (
    id            UUID         PRIMARY KEY,
    template_id   UUID         NOT NULL,
    tenant_id     UUID         NOT NULL,
    version       INTEGER      NOT NULL,
    subject       VARCHAR(500),
    body          TEXT         NOT NULL,
    required_vars JSONB        NOT NULL DEFAULT '[]'::jsonb,
    status        VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    published_at  TIMESTAMPTZ,
    CONSTRAINT fk_template_version_template FOREIGN KEY (template_id)
        REFERENCES template (id) ON DELETE CASCADE,
    CONSTRAINT fk_template_version_tenant FOREIGN KEY (tenant_id)
        REFERENCES tenant (id) ON DELETE CASCADE,
    CONSTRAINT uq_template_version UNIQUE (template_id, version),
    CONSTRAINT ck_template_version_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_template_version_number CHECK (version >= 1)
);

CREATE INDEX idx_template_version_template ON template_version (template_id, version DESC);

ALTER TABLE template
    ADD CONSTRAINT fk_template_current_version FOREIGN KEY (current_version_id)
        REFERENCES template_version (id) ON DELETE SET NULL;
