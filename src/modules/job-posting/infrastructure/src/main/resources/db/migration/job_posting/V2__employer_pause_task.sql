-- SAGA-DC-1: one task per ACTIVE posting of a deactivated employer (package §11, Saga §8).
CREATE TABLE employer_pause_task (
  employer_id    uuid        NOT NULL,
  job_posting_id uuid        NOT NULL,
  status         varchar(8)  NOT NULL DEFAULT 'PENDING',
  attempts       int         NOT NULL DEFAULT 0,
  created_at     timestamptz NOT NULL,
  done_at        timestamptz,
  PRIMARY KEY (employer_id, job_posting_id),
  CONSTRAINT ck_pause_task_status CHECK (status IN ('PENDING', 'DONE'))
);
CREATE INDEX ix_pause_task_pending ON employer_pause_task (created_at) WHERE status = 'PENDING';
CREATE INDEX ix_pause_task_posting ON employer_pause_task (job_posting_id);
