-- BC-09 CV and Job Posting Analysis: schema cv_job_analysis (package section 11).
-- Table names are unqualified: Flyway runs with the module schema as default (R22, R23).

CREATE TABLE parsed_resume (
  id              uuid        NOT NULL,
  resume_id       uuid        NOT NULL,
  job_seeker_id   uuid        NOT NULL,
  document_id     uuid        NOT NULL,
  file_type       varchar(8),
  status          varchar(16) NOT NULL,
  detected_language varchar(2),
  taxonomy_version bigint,
  failure_reason  varchar(32),
  requested_at    timestamptz NOT NULL,
  completed_at    timestamptz,
  version         bigint      NOT NULL,
  CONSTRAINT pk_parsed_resume PRIMARY KEY (id),
  CONSTRAINT ck_parsed_resume_status CHECK (status IN ('REQUESTED', 'EXTRACTING', 'PARSED', 'FAILED')),
  CONSTRAINT ck_parsed_resume_failure CHECK ((status = 'FAILED') = (failure_reason IS NOT NULL))
);

CREATE UNIQUE INDEX uq_parsed_resume_resume ON parsed_resume (resume_id);
CREATE INDEX ix_parsed_resume_seeker ON parsed_resume (job_seeker_id);

CREATE TABLE extracted_field (
  id                    uuid        NOT NULL,
  parsed_resume_id      uuid        NOT NULL,
  ordinal               int         NOT NULL,
  section               varchar(16) NOT NULL,
  raw_value             text        NOT NULL,
  normalized_skill_code varchar(64),
  confidence            smallint    NOT NULL,
  needs_review          boolean     NOT NULL,
  review_state          varchar(16) NOT NULL,
  corrected_value       text,
  decided_at            timestamptz,
  CONSTRAINT pk_extracted_field PRIMARY KEY (id),
  CONSTRAINT fk_extracted_field_resume FOREIGN KEY (parsed_resume_id)
    REFERENCES parsed_resume (id) ON DELETE CASCADE,
  CONSTRAINT ck_extracted_field_confidence CHECK (confidence BETWEEN 0 AND 100),
  CONSTRAINT ck_extracted_field_state CHECK (
    review_state IN ('SUGGESTED', 'ACCEPTED', 'REJECTED', 'CORRECTED')),
  CONSTRAINT ck_extracted_field_correction CHECK (
    (review_state = 'CORRECTED') = (corrected_value IS NOT NULL))
);

CREATE UNIQUE INDEX uq_extracted_field_ordinal ON extracted_field (parsed_resume_id, ordinal);

CREATE TABLE seeker_analysis (
  job_seeker_id                uuid        NOT NULL,
  profile                      jsonb       NOT NULL,
  profile_version              int         NOT NULL,
  built_from_taxonomy_version  bigint      NOT NULL,
  built_from_profile_revision  bigint      NOT NULL,
  excluded_items               jsonb       NOT NULL DEFAULT '[]',
  rebuilt_at                   timestamptz NOT NULL,
  version                      bigint      NOT NULL,
  CONSTRAINT pk_seeker_analysis PRIMARY KEY (job_seeker_id)
);

CREATE TABLE seeker_analysis_code (
  job_seeker_id uuid        NOT NULL,
  item_type     varchar(16) NOT NULL,
  code          varchar(64) NOT NULL,
  CONSTRAINT pk_seeker_analysis_code PRIMARY KEY (job_seeker_id, item_type, code),
  CONSTRAINT fk_seeker_analysis_code FOREIGN KEY (job_seeker_id)
    REFERENCES seeker_analysis (job_seeker_id) ON DELETE CASCADE
);

CREATE INDEX ix_seeker_analysis_code ON seeker_analysis_code (item_type, code);

CREATE TABLE job_analysis (
  job_posting_id               uuid        NOT NULL,
  employer_id                  uuid,
  profile                      jsonb       NOT NULL,
  profile_version              int         NOT NULL,
  built_from_taxonomy_version  bigint      NOT NULL,
  source_fingerprint           char(64)    NOT NULL,
  inferred_skill_codes         jsonb       NOT NULL DEFAULT '[]',
  inferred_fields              jsonb       NOT NULL DEFAULT '[]',
  excluded_items               jsonb       NOT NULL DEFAULT '[]',
  rebuilt_at                   timestamptz NOT NULL,
  version                      bigint      NOT NULL,
  CONSTRAINT pk_job_analysis PRIMARY KEY (job_posting_id)
);

CREATE TABLE job_analysis_code (
  job_posting_id uuid        NOT NULL,
  item_type      varchar(16) NOT NULL,
  code           varchar(64) NOT NULL,
  CONSTRAINT pk_job_analysis_code PRIMARY KEY (job_posting_id, item_type, code),
  CONSTRAINT fk_job_analysis_code FOREIGN KEY (job_posting_id)
    REFERENCES job_analysis (job_posting_id) ON DELETE CASCADE
);

CREATE INDEX ix_job_analysis_code ON job_analysis_code (item_type, code);

CREATE TABLE renormalization_task (
  id               uuid        NOT NULL,
  target_type      varchar(8)  NOT NULL,
  target_id        uuid        NOT NULL,
  taxonomy_version bigint      NOT NULL,
  status           varchar(12) NOT NULL,
  attempts         int         NOT NULL DEFAULT 0,
  last_error       text,
  created_at       timestamptz NOT NULL,
  processed_at     timestamptz,
  CONSTRAINT pk_renormalization_task PRIMARY KEY (id),
  CONSTRAINT ck_renorm_target CHECK (target_type IN ('SEEKER', 'JOB')),
  CONSTRAINT ck_renorm_status CHECK (status IN ('PENDING', 'DONE', 'FAILED'))
);

CREATE UNIQUE INDEX uq_renorm_task ON renormalization_task (target_type, target_id, taxonomy_version);
CREATE INDEX ix_renorm_pending ON renormalization_task (status, created_at) WHERE status = 'PENDING';

CREATE TABLE analysis_setting (
  setting_key   varchar(100) NOT NULL,
  setting_value varchar(200) NOT NULL,
  changed_at    timestamptz  NOT NULL,
  CONSTRAINT pk_analysis_setting PRIMARY KEY (setting_key)
);

-- Seed: the default low-confidence threshold. changed_at is old on purpose, so that every real
-- change of the setting wins over the seed.
INSERT INTO analysis_setting (setting_key, setting_value, changed_at)
VALUES ('cv-job-analysis.low-confidence-threshold', '70', timestamptz '2000-01-01 00:00:00+00');
