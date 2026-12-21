-- AccountDeletion process state (package §5.2, §11; Q-SAGA-01, Q-BC04-PL-04). No personal data:
-- kept after DELETED as compliance evidence.
CREATE TABLE account_deletion (
  job_seeker_id         uuid        NOT NULL,
  state                 varchar(16) NOT NULL,
  requested_at          timestamptz NOT NULL,
  deadline_at           timestamptz NOT NULL,
  retry_count           int         NOT NULL DEFAULT 0,
  last_retry_at         timestamptz NULL,
  completed_at          timestamptz NULL,
  escalated_at          timestamptz NULL,
  origin_event_id       uuid        NOT NULL,
  origin_correlation_id uuid        NOT NULL,
  version               bigint      NOT NULL,
  CONSTRAINT pk_account_deletion PRIMARY KEY (job_seeker_id)
);
CREATE INDEX ix_account_deletion_open ON account_deletion (state, deadline_at)
  WHERE state <> 'COMPLETED';
CREATE INDEX ix_account_deletion_requested ON account_deletion (requested_at)
  WHERE state <> 'COMPLETED' AND escalated_at IS NULL;

CREATE TABLE account_deletion_ack (
  job_seeker_id   uuid        NOT NULL,
  context         varchar(8)  NOT NULL,
  purged_at       timestamptz NOT NULL,
  source_event_id uuid        NOT NULL,
  recorded_at     timestamptz NOT NULL,
  CONSTRAINT pk_account_deletion_ack PRIMARY KEY (job_seeker_id, context),
  CONSTRAINT fk_ack_deletion FOREIGN KEY (job_seeker_id)
    REFERENCES account_deletion (job_seeker_id)
);
