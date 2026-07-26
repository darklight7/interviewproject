-- Phase 5: the in-app channel's sink.
--
-- IN_APP has no external provider: "delivering" means persisting a message the recipient later pulls
-- from their inbox. This table is that destination.

CREATE TABLE in_app_message (
    id           UUID         PRIMARY KEY,
    tenant_id    UUID         NOT NULL,
    recipient_id UUID         NOT NULL,
    delivery_id  UUID         NOT NULL,
    title        VARCHAR(500),
    body         TEXT         NOT NULL,
    read_at      TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_in_app_message_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id) ON DELETE CASCADE,
    CONSTRAINT fk_in_app_message_recipient FOREIGN KEY (recipient_id)
        REFERENCES recipient (id) ON DELETE CASCADE,
    CONSTRAINT fk_in_app_message_delivery FOREIGN KEY (delivery_id)
        REFERENCES delivery (id) ON DELETE CASCADE,
    -- One message per delivery: a retried delivery must not stack duplicates in the inbox.
    CONSTRAINT uq_in_app_message_delivery UNIQUE (delivery_id)
);

CREATE INDEX idx_in_app_message_recipient
    ON in_app_message (tenant_id, recipient_id, created_at DESC);

CREATE INDEX idx_in_app_message_unread
    ON in_app_message (tenant_id, recipient_id)
    WHERE read_at IS NULL;
