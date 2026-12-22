-- SAGA-AD-5: tombstone of a purged seeker (ID only), the purge guard of INV-BC09-27.
CREATE TABLE purged_seeker (
  job_seeker_id uuid        NOT NULL,
  purged_at     timestamptz NOT NULL,
  CONSTRAINT pk_purged_seeker PRIMARY KEY (job_seeker_id)
);
