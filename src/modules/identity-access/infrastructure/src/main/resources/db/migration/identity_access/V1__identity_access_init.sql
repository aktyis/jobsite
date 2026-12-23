-- BC-01 Identity & Access (package §11). outbox/inbox come from db/kernel/V0_1.
-- Unqualified names: ModuleFlywayMigrator sets search_path to identity_access.

CREATE TABLE user_account (
  user_account_id          uuid         NOT NULL,
  account_type             varchar(16)  NOT NULL,
  email                    varchar(254) NULL,
  mobile                   varchar(20)  NULL,
  preferred_language       char(2)      NOT NULL,
  status                   varchar(24)  NOT NULL,
  email_verified           boolean      NOT NULL DEFAULT false,
  mobile_verified          boolean      NOT NULL DEFAULT false,
  mfa_enabled              boolean      NOT NULL DEFAULT false,
  failed_login_count       int          NOT NULL DEFAULT 0,
  locked_until             timestamptz  NULL,
  purge_requested_at       timestamptz  NULL,
  purge_due_at             timestamptz  NULL,
  purge_causation_event_id uuid         NULL,
  created_at               timestamptz  NOT NULL,
  activated_at             timestamptz  NULL,
  purged_at                timestamptz  NULL,
  version                  bigint       NOT NULL,
  CONSTRAINT pk_user_account PRIMARY KEY (user_account_id)
);
CREATE UNIQUE INDEX ux_user_account_email ON user_account (email) WHERE email IS NOT NULL;
CREATE UNIQUE INDEX ux_user_account_mobile ON user_account (mobile) WHERE mobile IS NOT NULL;
CREATE INDEX ix_user_account_status ON user_account (status);
CREATE INDEX ix_user_account_purge_due ON user_account (purge_due_at)
  WHERE status = 'PURGE_PENDING';

CREATE TABLE role_assignment (
  user_account_id uuid        NOT NULL REFERENCES user_account ON DELETE CASCADE,
  role            varchar(32) NOT NULL,
  assigned_by     uuid        NULL,
  assigned_at     timestamptz NOT NULL,
  CONSTRAINT pk_role_assignment PRIMARY KEY (user_account_id, role)
);
CREATE INDEX ix_role_assignment_role ON role_assignment (role);

CREATE TABLE otp_challenge (
  challenge_id    uuid         NOT NULL,
  user_account_id uuid         NOT NULL REFERENCES user_account ON DELETE CASCADE,
  purpose         varchar(24)  NOT NULL,
  secret_hash     varchar(100) NOT NULL,
  issued_at       timestamptz  NOT NULL,
  expires_at      timestamptz  NOT NULL,
  attempt_count   int          NOT NULL DEFAULT 0,
  max_attempts    int          NOT NULL,
  consumed_at     timestamptz  NULL,
  invalidated_at  timestamptz  NULL,
  CONSTRAINT pk_otp_challenge PRIMARY KEY (challenge_id)
);
CREATE UNIQUE INDEX ux_otp_open ON otp_challenge (user_account_id, purpose)
  WHERE consumed_at IS NULL AND invalidated_at IS NULL;
CREATE INDEX ix_otp_issued ON otp_challenge (user_account_id, purpose, issued_at DESC);

CREATE TABLE user_session (
  session_id      uuid        NOT NULL,
  user_account_id uuid        NOT NULL REFERENCES user_account,
  created_at      timestamptz NOT NULL,
  last_seen_at    timestamptz NOT NULL,
  idle_expires_at timestamptz NOT NULL,
  mfa_verified    boolean     NOT NULL,
  ended_at        timestamptz NULL,
  end_reason      varchar(16) NULL,
  CONSTRAINT pk_user_session PRIMARY KEY (session_id)
);
CREATE INDEX ix_session_user ON user_session (user_account_id) WHERE ended_at IS NULL;

CREATE TABLE mfa_enrollment_ticket (
  ticket_id       uuid         NOT NULL,
  user_account_id uuid         NOT NULL REFERENCES user_account,
  token_hash      varchar(100) NOT NULL,
  issued_at       timestamptz  NOT NULL,
  expires_at      timestamptz  NOT NULL,
  consumed_at     timestamptz  NULL,
  CONSTRAINT pk_mfa_enrollment_ticket PRIMARY KEY (ticket_id)
);
CREATE INDEX ix_mfa_ticket_user ON mfa_enrollment_ticket (user_account_id);

-- Range-partitioned by month on occurred_at; AccessLogPartitionMaintainer adds future months and
-- the retention job drops old ones (DDL, not row deletes). The DEFAULT partition catches the rest.
CREATE TABLE access_log_entry (
  entry_id        uuid         NOT NULL,
  occurred_at     timestamptz  NOT NULL,
  event_type      varchar(40)  NOT NULL,
  user_account_id uuid         NULL,
  actor_id        uuid         NULL,
  source_ip       inet         NULL,
  user_agent      varchar(256) NULL,
  outcome         varchar(8)   NOT NULL,
  detail_code     varchar(64)  NULL,
  CONSTRAINT pk_access_log_entry PRIMARY KEY (entry_id, occurred_at)
) PARTITION BY RANGE (occurred_at);
CREATE INDEX ix_access_user_time ON access_log_entry (user_account_id, occurred_at DESC);
CREATE INDEX ix_access_type_time ON access_log_entry (event_type, occurred_at DESC);
CREATE INDEX ix_access_time ON access_log_entry (occurred_at DESC);
CREATE TABLE access_log_entry_default PARTITION OF access_log_entry DEFAULT;

DO $$
DECLARE
  m date := date_trunc('month', now() AT TIME ZONE 'UTC')::date - interval '1 month';
  stop_at date := date_trunc('month', now() AT TIME ZONE 'UTC')::date + interval '2 months';
BEGIN
  WHILE m <= stop_at LOOP
    EXECUTE format(
      'CREATE TABLE IF NOT EXISTS access_log_entry_%s PARTITION OF access_log_entry'
        || ' FOR VALUES FROM (%L) TO (%L)',
      to_char(m, 'YYYYMM'), m::timestamp AT TIME ZONE 'UTC',
      (m + interval '1 month')::timestamp AT TIME ZONE 'UTC');
    m := m + interval '1 month';
  END LOOP;
END $$;

CREATE TABLE security_setting (
  setting_key     varchar(96)  NOT NULL,
  setting_value   varchar(256) NOT NULL,
  updated_at      timestamptz  NOT NULL,
  source_event_id uuid         NULL,
  CONSTRAINT pk_security_setting PRIMARY KEY (setting_key)
);

-- LocalExternalIdentityProvider only. The foreign key is checked at commit: the IdP port creates
-- the credential before the account row is inserted in the same transaction.
CREATE TABLE local_credential (
  user_account_id uuid         NOT NULL,
  password_hash   varchar(100) NULL,
  totp_secret_enc varchar(256) NULL,
  totp_confirmed  boolean      NOT NULL DEFAULT false,
  updated_at      timestamptz  NOT NULL,
  CONSTRAINT pk_local_credential PRIMARY KEY (user_account_id),
  CONSTRAINT fk_local_credential_account FOREIGN KEY (user_account_id)
    REFERENCES user_account ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);
