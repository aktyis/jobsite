-- BC-14 follow-up retry of identity-access steps (Q-SAGA-03) and the SLA warning mark of the
-- verification queue (Q-SAGA-05).
CREATE TABLE back_office.admin_follow_up (
  id                     uuid         NOT NULL,
  correlation_id         uuid         NOT NULL,
  action                 varchar(48)  NOT NULL,
  target_user_account_id uuid         NOT NULL,
  reason_code            varchar(32),
  admin_id               uuid         NOT NULL,
  status                 varchar(8)   NOT NULL,
  attempts               int          NOT NULL DEFAULT 0,
  next_attempt_at        timestamptz  NOT NULL,
  last_error             varchar(100),
  created_at             timestamptz  NOT NULL,
  updated_at             timestamptz  NOT NULL,
  CONSTRAINT pk_admin_follow_up PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uq_follow_up
  ON back_office.admin_follow_up (correlation_id, action, target_user_account_id);
CREATE INDEX ix_follow_up_due
  ON back_office.admin_follow_up (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX ix_follow_up_status ON back_office.admin_follow_up (status, created_at);

ALTER TABLE back_office.verification_queue_entry ADD COLUMN sla_warned_at timestamptz;
