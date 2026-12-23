-- Weekly batch: one node claims a week (lease); a late finisher never moves the run back.
ALTER TABLE weekly_batch_run ADD COLUMN claimed_by text;
ALTER TABLE weekly_batch_run ADD COLUMN claimed_until timestamptz;

-- New matches are stored with version 1 (a version 0 row would be indistinguishable from a
-- concurrent insert of the same pair).
UPDATE match SET version = version + 1 WHERE version = 0;
