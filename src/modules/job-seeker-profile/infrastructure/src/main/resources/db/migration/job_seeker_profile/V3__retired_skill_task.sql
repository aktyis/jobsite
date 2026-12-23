-- Work queue of retired-skill flagging, one row per seeker and release (Q-BC04-PL-03).
CREATE TABLE retired_skill_task (
  job_seeker_id    uuid        NOT NULL,
  taxonomy_version bigint      NOT NULL,
  skill_codes      jsonb       NOT NULL,
  created_at       timestamptz NOT NULL,
  CONSTRAINT pk_retired_skill_task PRIMARY KEY (job_seeker_id, taxonomy_version)
);
CREATE INDEX ix_retired_skill_task_created ON retired_skill_task (created_at);
