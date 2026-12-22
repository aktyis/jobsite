-- BC-07 Job Posting baseline (package §11). Unqualified names: ModuleFlywayMigrator sets
-- search_path = job_posting. Kernel outbox/inbox come from the kernel migration (Q-BC07-P04).

CREATE TABLE job_posting (
  id                       uuid          PRIMARY KEY,
  source_type              varchar(16)   NOT NULL,
  employer_id              uuid,
  partner_id               uuid,
  external_job_ref         varchar(255),
  source_name              varchar(255),
  backlink_url             varchar(2048),
  hiring_organization_name varchar(255),
  title                    varchar(200)  NOT NULL,
  title_language           varchar(8),
  summary                  text          NOT NULL,
  summary_language         varchar(8),
  occupation_code          varchar(64),
  contract_type            varchar(32),
  education_level          varchar(64),
  education_level_rank     int,
  experience_min           int,
  experience_max           int,
  work_arrangement         varchar(16)   NOT NULL,
  location_governorate     varchar(64),
  location_locality        varchar(128),
  gender_requirement       varchar(16)   NOT NULL DEFAULT 'ANY',
  gender_justification     text,
  headcount                int           NOT NULL,
  salary_min               numeric(12,2),
  salary_max               numeric(12,2),
  salary_currency          char(3),
  deadline_date            date          NOT NULL,
  auto_close               boolean       NOT NULL,
  visibility               varchar(16)   NOT NULL,
  visibility_audience      varchar(255),
  external_link            varchar(2048),
  status                   varchar(16)   NOT NULL,
  published_at             timestamptz,
  created_at               timestamptz   NOT NULL DEFAULT now(),
  updated_at               timestamptz   NOT NULL DEFAULT now(),
  version                  bigint        NOT NULL DEFAULT 0,
  CONSTRAINT ck_job_posting_source_type CHECK (source_type IN ('EMPLOYER', 'PARTNER')),
  CONSTRAINT ck_job_posting_employer CHECK ((source_type = 'EMPLOYER') = (employer_id IS NOT NULL)),
  CONSTRAINT ck_job_posting_language CHECK (
    source_type = 'PARTNER' OR (title_language IS NOT NULL AND summary_language IS NOT NULL))
);

CREATE UNIQUE INDEX uq_job_posting_partner_ref
  ON job_posting (partner_id, external_job_ref) WHERE source_type = 'PARTNER';
CREATE INDEX ix_job_posting_employer_status ON job_posting (employer_id, status);
-- Partial: only ACTIVE auto-close postings can fall due, so the index stays small and the
-- published-window scans (ix_job_posting_status_published) are not confused with it.
CREATE INDEX ix_job_posting_expiry ON job_posting (status, auto_close, deadline_date)
  WHERE status = 'ACTIVE' AND auto_close;
CREATE INDEX ix_job_posting_status_published ON job_posting (status, published_at);

CREATE TABLE job_posting_skill (
  job_posting_id uuid        NOT NULL REFERENCES job_posting (id) ON DELETE CASCADE,
  skill_code     varchar(64) NOT NULL,
  importance     varchar(16) NOT NULL,
  PRIMARY KEY (job_posting_id, skill_code)
);
CREATE INDEX ix_job_posting_skill_code ON job_posting_skill (skill_code);

CREATE TABLE job_posting_language (
  job_posting_id uuid        NOT NULL REFERENCES job_posting (id) ON DELETE CASCADE,
  language       varchar(8)  NOT NULL,
  level_code     varchar(32) NOT NULL,
  PRIMARY KEY (job_posting_id, language)
);

CREATE TABLE job_posting_status_history (
  job_posting_id uuid        NOT NULL REFERENCES job_posting (id) ON DELETE CASCADE,
  sequence       int         NOT NULL,
  from_status    varchar(16),
  to_status      varchar(16) NOT NULL,
  at             timestamptz NOT NULL,
  actor          varchar(16) NOT NULL,
  actor_id       uuid,
  reason         text,
  moderator_note text,
  PRIMARY KEY (job_posting_id, sequence)
);

-- The history is append-only (INV-BC07-07, Q-BC07-P15).
CREATE FUNCTION job_posting_status_history_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'job_posting_status_history is insert-only';
END
$$;
CREATE TRIGGER trg_job_posting_status_history_immutable
  BEFORE UPDATE OR DELETE ON job_posting_status_history
  FOR EACH ROW EXECUTE FUNCTION job_posting_status_history_immutable();

CREATE TABLE job_posting_flagged_code (
  job_posting_id     uuid        NOT NULL REFERENCES job_posting (id) ON DELETE CASCADE,
  code_type          varchar(16) NOT NULL,
  code               varchar(64) NOT NULL,
  retired_in_version bigint      NOT NULL,
  flagged_at         timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (job_posting_id, code_type, code)
);
