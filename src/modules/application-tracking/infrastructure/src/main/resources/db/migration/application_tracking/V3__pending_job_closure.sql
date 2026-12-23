-- Work items of the closure worker: one row per job (redelivery is an upsert).
CREATE TABLE pending_job_closure (
  job_posting_id uuid        NOT NULL,
  reason         varchar(16) NOT NULL,
  requested_at   timestamptz NOT NULL,
  CONSTRAINT pk_pending_job_closure PRIMARY KEY (job_posting_id)
);
