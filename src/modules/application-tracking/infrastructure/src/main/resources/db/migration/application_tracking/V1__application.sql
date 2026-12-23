-- BC-13 Application Tracking: schema application_tracking (package section 11).
-- Table names are unqualified: Flyway runs with the module schema as default (R22, R23).
-- No foreign key leaves the schema; the child tables reference application inside it.
-- job_seeker_id, snapshot_id, resume_document_id and snapshot_captured_at are NULL after a purge.

CREATE TABLE application (
  id                    uuid         NOT NULL,
  job_seeker_id         uuid,
  job_posting_id        uuid         NOT NULL,
  employer_id           uuid         NOT NULL,
  status                varchar(16)  NOT NULL,
  submitted_at          timestamptz  NOT NULL,
  last_status_change_at timestamptz  NOT NULL,
  snapshot_id           uuid,
  resume_document_id    uuid,
  snapshot_captured_at  timestamptz,
  job_title             varchar(300) NOT NULL,
  job_title_language    varchar(2)   NOT NULL,
  employer_name         varchar(200),
  purged                boolean      NOT NULL DEFAULT false,
  version               bigint       NOT NULL,
  CONSTRAINT pk_application PRIMARY KEY (id),
  CONSTRAINT uq_application_seeker_job UNIQUE (job_seeker_id, job_posting_id)
);

CREATE INDEX ix_application_job_status ON application (job_posting_id, status);
CREATE INDEX ix_application_seeker ON application (job_seeker_id, submitted_at DESC);
CREATE INDEX ix_application_employer ON application (employer_id, submitted_at DESC)
  WHERE purged = false;

-- Append-only history; the only UPDATE in code nulls actor_user_account_id of APPLICANT rows on purge.
CREATE TABLE application_status_change (
  application_id        uuid        NOT NULL,
  sequence              int         NOT NULL,
  from_status           varchar(16),
  to_status             varchar(16) NOT NULL,
  actor_type            varchar(16) NOT NULL,
  actor_user_account_id uuid,
  closure_reason        varchar(16),
  at                    timestamptz NOT NULL,
  CONSTRAINT pk_application_status_change PRIMARY KEY (application_id, sequence),
  CONSTRAINT fk_application_status_change_application FOREIGN KEY (application_id)
    REFERENCES application (id)
);
