-- SAGA-DC-2 (Q-SAGA-04): one row per seeker, hidden while the seeker is deactivated.
CREATE TABLE applicant_visibility (
  job_seeker_id uuid        NOT NULL,
  hidden        boolean     NOT NULL,
  changed_at    timestamptz NOT NULL,
  CONSTRAINT pk_applicant_visibility PRIMARY KEY (job_seeker_id)
);

CREATE INDEX ix_applicant_hidden ON applicant_visibility (job_seeker_id) WHERE hidden;

-- SAGA-AD-8: tombstone of a purged seeker (ID and time only, INV-BC13-17).
CREATE TABLE purged_seeker (
  job_seeker_id uuid        NOT NULL,
  purged_at     timestamptz NOT NULL,
  CONSTRAINT pk_purged_seeker PRIMARY KEY (job_seeker_id)
);
