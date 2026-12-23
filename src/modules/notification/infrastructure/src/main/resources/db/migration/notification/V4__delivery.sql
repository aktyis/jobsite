-- BC-15 Notification: delivery log and digest items (package section 11, V4).
CREATE TABLE delivery (
    id                  uuid         PRIMARY KEY,
    recipient_id        uuid         NOT NULL,
    notification_type   varchar(48)  NOT NULL,
    channel             varchar(8)   NOT NULL,
    template_key        varchar(64)  NOT NULL,
    params              jsonb        NOT NULL,
    source_event_id     uuid,
    contact_source      varchar(20)  NOT NULL DEFAULT 'LOOKUP',
    status              varchar(16)  NOT NULL,
    attempts            int          NOT NULL,
    next_attempt_at     timestamptz,
    masked_address      varchar(64),
    last_error_code     varchar(100),
    provider_message_id varchar(200),
    created_at          timestamptz  NOT NULL,
    sent_at             timestamptz,
    final_at            timestamptz,
    version             bigint       NOT NULL
);

CREATE UNIQUE INDEX uq_delivery_source
    ON delivery (source_event_id, recipient_id, notification_type, channel)
    WHERE source_event_id IS NOT NULL;

CREATE INDEX ix_delivery_due
    ON delivery (status, next_attempt_at)
    WHERE status = 'PENDING';

CREATE INDEX ix_delivery_search
    ON delivery (recipient_id, created_at DESC);

CREATE INDEX ix_delivery_type_status
    ON delivery (notification_type, status, created_at DESC);

CREATE TABLE digest_item (
    id                 uuid         PRIMARY KEY,
    recipient_id       uuid         NOT NULL,
    notification_type  varchar(48)  NOT NULL,
    params             jsonb        NOT NULL,
    source_event_id    uuid         NOT NULL,
    created_at         timestamptz  NOT NULL,
    digested_at        timestamptz,
    digest_delivery_id uuid         REFERENCES delivery (id)
);

CREATE UNIQUE INDEX uq_digest_source
    ON digest_item (source_event_id, recipient_id, notification_type);

CREATE INDEX ix_digest_pending
    ON digest_item (recipient_id)
    WHERE digested_at IS NULL;
