-- BC-10 local projections: consent (#47) and purged-seeker tombstones (#8).

CREATE TABLE seeker_consent (
  job_seeker_id   uuid        PRIMARY KEY,
  consent_given   boolean     NOT NULL,
  changed_at      timestamptz NOT NULL,
  source_event_id uuid        NOT NULL
);

CREATE TABLE purged_seeker (
  job_seeker_id uuid        PRIMARY KEY,
  purged_at     timestamptz NOT NULL
);
