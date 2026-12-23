-- BC-15 Notification: user preferences (package section 11, V2).
CREATE TABLE notification_preferences (
    user_account_id uuid        PRIMARY KEY,
    sms_opted_in    boolean     NOT NULL DEFAULT false,
    sms_changed_at  timestamptz,
    version         bigint      NOT NULL
);

CREATE TABLE notification_preference (
    user_account_id   uuid        NOT NULL,
    notification_type varchar(48) NOT NULL,
    email_enabled     boolean     NOT NULL,
    in_app_enabled    boolean     NOT NULL,
    email_frequency   varchar(16) NOT NULL,
    updated_at        timestamptz NOT NULL,
    PRIMARY KEY (user_account_id, notification_type)
);
