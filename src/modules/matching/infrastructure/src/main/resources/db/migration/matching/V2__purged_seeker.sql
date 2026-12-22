-- Tombstone of a purged seeker: the ID and the time only (INV-BC11-36, SAGA-AD-6).
CREATE TABLE purged_seeker (
  job_seeker_id uuid        NOT NULL,
  purged_at     timestamptz NOT NULL,
  CONSTRAINT pk_purged_seeker PRIMARY KEY (job_seeker_id)
);
