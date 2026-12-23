-- BC-12 Job Discovery: schema job_discovery (package section 11.1).
-- Table names are unqualified: Flyway runs with the module schema as default (R22, R23).
-- No foreign key leaves the schema. The kernel creates the inbox and the outbox.

CREATE TABLE interested_list (
  job_seeker_id uuid        NOT NULL,
  created_at    timestamptz NOT NULL,
  version       bigint      NOT NULL DEFAULT 0,
  CONSTRAINT pk_interested_list PRIMARY KEY (job_seeker_id)
);

CREATE TABLE saved_job (
  job_seeker_id  uuid        NOT NULL,
  job_posting_id uuid        NOT NULL,
  saved_at       timestamptz NOT NULL,
  CONSTRAINT pk_saved_job PRIMARY KEY (job_seeker_id, job_posting_id)
);

CREATE INDEX ix_saved_job_posting ON saved_job (job_posting_id);

CREATE TABLE saved_search (
  id               uuid         NOT NULL,
  owner_id         uuid         NOT NULL,
  name             varchar(100) NOT NULL,
  name_normalized  varchar(100) NOT NULL,
  criteria         jsonb        NOT NULL,
  alert_enabled    boolean      NOT NULL,
  alert_delivery   varchar(16)  NOT NULL,
  alerts_suspended boolean      NOT NULL DEFAULT false,
  created_at       timestamptz  NOT NULL,
  updated_at       timestamptz  NOT NULL,
  version          bigint       NOT NULL DEFAULT 0,
  CONSTRAINT pk_saved_search PRIMARY KEY (id),
  CONSTRAINT ck_saved_search_delivery CHECK (alert_delivery IN ('IMMEDIATE', 'DIGEST'))
);

CREATE UNIQUE INDEX uq_saved_search_owner_name ON saved_search (owner_id, name_normalized);
CREATE INDEX ix_saved_search_owner ON saved_search (owner_id);

-- One row per (saved search, job) that produced an alert: the idempotency key of INV-BC12-10.
CREATE TABLE saved_search_match (
  saved_search_id uuid        NOT NULL,
  job_posting_id  uuid        NOT NULL,
  job_seeker_id   uuid        NOT NULL,
  matched_at      timestamptz NOT NULL,
  CONSTRAINT pk_saved_search_match PRIMARY KEY (saved_search_id, job_posting_id)
);

CREATE INDEX ix_ssm_seeker ON saved_search_match (job_seeker_id);

-- Source of truth of "alerts suspended" per seeker (INV-BC12-14).
CREATE TABLE seeker_alert_state (
  job_seeker_id uuid        NOT NULL,
  suspended     boolean     NOT NULL,
  changed_at    timestamptz NOT NULL,
  CONSTRAINT pk_seeker_alert_state PRIMARY KEY (job_seeker_id)
);
