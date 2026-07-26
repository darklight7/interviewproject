-- Phase 4: notifications and the delivery outbox.

CREATE TABLE notification (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL,
    recipient_id       UUID         NOT NULL,
    template_key       VARCHAR(120) NOT NULL,
    requested_channels TEXT[]       NOT NULL,
    variables          JSONB        NOT NULL DEFAULT '{}'::jsonb,
    priority           INTEGER      NOT NULL DEFAULT 0,
    scheduled_at       TIMESTAMPTZ,
    status             VARCHAR(30)  NOT NULL,
    idempotency_key    VARCHAR(200),
    request_hash       VARCHAR(64),
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_notification_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id) ON DELETE CASCADE,
    CONSTRAINT fk_notification_recipient FOREIGN KEY (recipient_id)
        REFERENCES recipient (id) ON DELETE CASCADE,
    CONSTRAINT ck_notification_status CHECK (status IN
        ('PENDING', 'PARTIALLY_DELIVERED', 'DELIVERED', 'FAILED', 'CANCELLED', 'SUPPRESSED')),
    CONSTRAINT ck_notification_priority CHECK (priority BETWEEN 0 AND 9)
);

-- Partial unique index: idempotency keys are unique per tenant, but the vast majority of sends do not
-- supply one and must not collide on NULL.
CREATE UNIQUE INDEX uq_notification_idempotency
    ON notification (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_notification_tenant_created ON notification (tenant_id, created_at DESC);
CREATE INDEX idx_notification_recipient ON notification (recipient_id);

-- The outbox. One row per (notification, channel). Rendered content is snapshotted here at enqueue
-- time so the delivery record shows exactly what was sent, independent of later template edits.
CREATE TABLE delivery (
    id                  UUID         PRIMARY KEY,
    tenant_id           UUID         NOT NULL,
    notification_id     UUID         NOT NULL,
    recipient_id        UUID         NOT NULL,
    channel             VARCHAR(20)  NOT NULL,
    resolved_address    VARCHAR(512),
    template_version_id UUID,
    rendered_subject    VARCHAR(500),
    rendered_body       TEXT,
    state               VARCHAR(20)  NOT NULL,
    attempt_count       INTEGER      NOT NULL DEFAULT 0,
    max_attempts        INTEGER      NOT NULL,
    priority            INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at     TIMESTAMPTZ,
    dedupe_key          VARCHAR(100) NOT NULL,
    locked_by           VARCHAR(100),
    locked_at           TIMESTAMPTZ,
    last_error          TEXT,
    suppression_reason  VARCHAR(200),
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_delivery_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id) ON DELETE CASCADE,
    CONSTRAINT fk_delivery_notification FOREIGN KEY (notification_id)
        REFERENCES notification (id) ON DELETE CASCADE,
    CONSTRAINT fk_delivery_template_version FOREIGN KEY (template_version_id)
        REFERENCES template_version (id) ON DELETE SET NULL,
    CONSTRAINT uq_delivery_dedupe_key UNIQUE (dedupe_key),
    CONSTRAINT ck_delivery_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'IN_APP')),
    CONSTRAINT ck_delivery_state CHECK (state IN
        ('PENDING', 'IN_FLIGHT', 'DELIVERED', 'FAILED', 'DEAD_LETTER', 'SUPPRESSED', 'CANCELLED')),
    CONSTRAINT ck_delivery_attempts CHECK (attempt_count >= 0 AND max_attempts >= 1),
    -- Anything still queued must have a time to run at, or the poller would never pick it up.
    CONSTRAINT ck_delivery_next_attempt CHECK (state <> 'PENDING' OR next_attempt_at IS NOT NULL)
);

-- The dispatch poller's hot path: only PENDING rows are indexed, so the index stays small even when
-- the table holds millions of completed deliveries.
CREATE INDEX idx_delivery_claimable
    ON delivery (next_attempt_at, priority DESC)
    WHERE state = 'PENDING';

CREATE INDEX idx_delivery_tenant_claimable
    ON delivery (tenant_id, next_attempt_at)
    WHERE state = 'PENDING';

CREATE INDEX idx_delivery_notification ON delivery (notification_id);
CREATE INDEX idx_delivery_tenant_state ON delivery (tenant_id, state);
-- Supports the stuck-claim reaper introduced in Phase 6.
CREATE INDEX idx_delivery_in_flight ON delivery (locked_at) WHERE state = 'IN_FLIGHT';
