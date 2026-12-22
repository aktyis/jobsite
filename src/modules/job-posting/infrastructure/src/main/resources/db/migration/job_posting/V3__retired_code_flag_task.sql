-- #36 flagging tasks (Q-BC07-P05): one per (posting, taxonomy release).
CREATE TABLE retired_code_flag_task (
  job_posting_id   uuid        NOT NULL,
  taxonomy_version bigint      NOT NULL,
  skill_codes      text[]      NOT NULL DEFAULT '{}',
  occupation_codes text[]      NOT NULL DEFAULT '{}',
  created_at       timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (job_posting_id, taxonomy_version)
);
CREATE INDEX ix_retired_code_flag_task_created ON retired_code_flag_task (created_at);
