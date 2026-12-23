-- Reconciler keyset over the open processes by id (code review S1, S5).
CREATE INDEX ix_account_deletion_open_id ON account_deletion (job_seeker_id)
  WHERE state <> 'COMPLETED';

-- Retired-skill task retry with backoff (arch review S-3).
ALTER TABLE retired_skill_task
  ADD COLUMN attempts        int         NOT NULL DEFAULT 0,
  ADD COLUMN next_attempt_at timestamptz NULL;
CREATE INDEX ix_retired_skill_task_due ON retired_skill_task (created_at, job_seeker_id);
