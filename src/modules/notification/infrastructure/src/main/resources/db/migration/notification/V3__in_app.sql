-- BC-15 Notification: in-app notification center (package section 11, V3).
CREATE TABLE in_app_notification (
    id                uuid         PRIMARY KEY,
    recipient_id      uuid         NOT NULL,
    notification_type varchar(48)  NOT NULL,
    category          varchar(24)  NOT NULL,
    params            jsonb        NOT NULL,
    action_path       varchar(300),
    source_event_id   uuid         NOT NULL,
    created_at        timestamptz  NOT NULL,
    read_at           timestamptz,
    deleted_at        timestamptz,
    version           bigint       NOT NULL
);

CREATE UNIQUE INDEX uq_in_app_source
    ON in_app_notification (source_event_id, recipient_id, notification_type);

CREATE INDEX ix_in_app_recipient
    ON in_app_notification (recipient_id, created_at DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX ix_in_app_unread
    ON in_app_notification (recipient_id)
    WHERE read_at IS NULL AND deleted_at IS NULL;
