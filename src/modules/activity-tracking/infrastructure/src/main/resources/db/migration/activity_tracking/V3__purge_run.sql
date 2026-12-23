-- BC-10 retention purge-run log (INV-BC10-08); never purged.

CREATE TABLE purge_run (
  id             uuid          PRIMARY KEY,
  started_at     timestamptz   NOT NULL,
  finished_at    timestamptz,
  status         varchar(12)   NOT NULL,
  deleted_counts jsonb         NOT NULL DEFAULT '{}',
  total_deleted  bigint        NOT NULL DEFAULT 0,
  error          varchar(1000)
);

CREATE INDEX ix_purge_run_started ON purge_run (started_at DESC);
