-- The stored copy of the confirmed profile taken at submission: insert-only, deleted on purge.
CREATE TABLE profile_snapshot (
  id               uuid        NOT NULL,
  application_id   uuid        NOT NULL,
  profile_json     jsonb       NOT NULL,
  profile_revision bigint      NOT NULL,
  captured_at      timestamptz NOT NULL,
  CONSTRAINT pk_profile_snapshot PRIMARY KEY (id),
  CONSTRAINT uq_profile_snapshot_application UNIQUE (application_id),
  CONSTRAINT fk_profile_snapshot_application FOREIGN KEY (application_id)
    REFERENCES application (id)
);
