-- Tombstone of a purged seeker: the ID and the time only (INV-BC12-15, SAGA-AD-7).
CREATE TABLE purged_seeker (
  job_seeker_id uuid        NOT NULL,
  purged_at     timestamptz NOT NULL,
  CONSTRAINT pk_purged_seeker PRIMARY KEY (job_seeker_id)
);
