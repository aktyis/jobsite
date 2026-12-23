-- BC-14 moderation cases (package section 5.3, section 11). reason_code is the BC-07 suspension
-- reason code of SUSPEND and REMOVE decisions (null for REINSTATE).
CREATE TABLE back_office.moderation_case (
  id                    uuid          NOT NULL,
  job_posting_id        uuid          NOT NULL,
  decision              varchar(16)   NOT NULL,
  reason_code           varchar(40),
  reason                varchar(1000) NOT NULL,
  moderator_id          uuid          NOT NULL,
  decided_at            timestamptz   NOT NULL,
  outcome               varchar(16)   NOT NULL,
  owner_error_code      varchar(100),
  audit_entry_id        uuid          NOT NULL,
  suspend_audit_entry_id uuid,
  version               bigint        NOT NULL DEFAULT 0,
  CONSTRAINT pk_moderation_case PRIMARY KEY (id)
);

CREATE INDEX ix_moderation_case_job
  ON back_office.moderation_case (job_posting_id, decided_at DESC);
