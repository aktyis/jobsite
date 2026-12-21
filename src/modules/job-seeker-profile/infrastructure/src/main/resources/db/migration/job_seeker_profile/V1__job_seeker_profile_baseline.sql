-- BC-04 Job Seeker Profile (package §11). outbox/inbox come from db/kernel/V0_1.
CREATE TABLE job_seeker (
  id                          uuid          NOT NULL,
  first_name                  varchar(100)  NULL,
  last_name                   varchar(100)  NULL,
  email                       varchar(254)  NULL,
  mobile                      varchar(16)   NULL,
  gender                      varchar(16)   NULL,
  preferred_language          varchar(2)    NOT NULL,
  account_status              varchar(24)   NOT NULL,
  onboarding_level            smallint      NOT NULL,
  recent_salary_amount        numeric(12,2) NULL,
  recent_salary_currency      char(3)       NULL,
  current_governorate         varchar(64)   NULL,
  current_locality            varchar(128)  NULL,
  current_line                varchar(256)  NULL,
  permanent_governorate       varchar(64)   NULL,
  permanent_locality          varchar(128)  NULL,
  permanent_line              varchar(256)  NULL,
  bio                         text          NULL,
  bio_language                varchar(2)    NULL,
  personal_statement          text          NULL,
  personal_statement_language varchar(2)    NULL,
  preferences                 jsonb         NOT NULL DEFAULT '{}',
  visibility                  varchar(8)    NOT NULL DEFAULT 'PUBLIC',
  behavior_consent_given      boolean       NOT NULL DEFAULT false,
  behavior_consent_changed_at timestamptz   NULL,
  public_link_token           varchar(64)   NULL,
  public_link_created_at      timestamptz   NULL,
  public_fields               jsonb         NOT NULL DEFAULT '[]',
  parse_failed                boolean       NOT NULL DEFAULT false,
  deactivation_reason         varchar(500)  NULL,
  deactivated_by_admin        boolean       NULL,
  deactivated_at              timestamptz   NULL,
  nudges_dismissed_at         timestamptz   NULL,
  registered_at               timestamptz   NOT NULL,
  deleted_at                  timestamptz   NULL,
  version                     bigint        NOT NULL,
  CONSTRAINT pk_job_seeker PRIMARY KEY (id)
);

-- Partial: DELETED seekers have NULL contact data and free the values (INV-BC04-15).
CREATE UNIQUE INDEX uq_job_seeker_email ON job_seeker (email) WHERE email IS NOT NULL;
CREATE UNIQUE INDEX uq_job_seeker_mobile ON job_seeker (mobile) WHERE mobile IS NOT NULL;
CREATE UNIQUE INDEX uq_job_seeker_public_link_token ON job_seeker (public_link_token)
  WHERE public_link_token IS NOT NULL;
CREATE INDEX ix_job_seeker_status ON job_seeker (account_status);

CREATE TABLE education_entry (
  id              uuid         NOT NULL,
  job_seeker_id   uuid         NOT NULL,
  education_level varchar(32)  NOT NULL,
  field_of_study  varchar(200) NULL,
  institution     varchar(200) NOT NULL,
  start_date      date         NULL,
  end_date        date         NULL,
  position        smallint     NOT NULL,
  CONSTRAINT pk_education_entry PRIMARY KEY (id),
  CONSTRAINT fk_education_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);
CREATE INDEX ix_education_seeker ON education_entry (job_seeker_id);

CREATE TABLE experience_entry (
  id              uuid         NOT NULL,
  job_seeker_id   uuid         NOT NULL,
  company         varchar(200) NOT NULL,
  occupation_code varchar(64)  NULL,
  role_title      varchar(200) NULL,
  from_month      date         NULL,
  to_month        date         NULL,
  position        smallint     NOT NULL,
  CONSTRAINT pk_experience_entry PRIMARY KEY (id),
  CONSTRAINT fk_experience_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);
CREATE INDEX ix_experience_seeker ON experience_entry (job_seeker_id);

CREATE TABLE skill_entry (
  id            uuid        NOT NULL,
  job_seeker_id uuid        NOT NULL,
  skill_code    varchar(64) NOT NULL,
  importance    varchar(16) NOT NULL,
  skill_type    varchar(8)  NOT NULL,
  source        varchar(8)  NOT NULL,
  retired_flag  boolean     NOT NULL DEFAULT false,
  position      smallint    NOT NULL,
  CONSTRAINT pk_skill_entry PRIMARY KEY (id),
  CONSTRAINT fk_skill_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX uq_skill_entry ON skill_entry (job_seeker_id, skill_code);
CREATE INDEX ix_skill_entry_code ON skill_entry (skill_code);

CREATE TABLE training_entry (
  id                    uuid         NOT NULL,
  job_seeker_id         uuid         NOT NULL,
  training_program_code varchar(64)  NULL,
  title                 varchar(200) NOT NULL,
  issuer                varchar(200) NULL,
  training_date         date         NULL,
  position              smallint     NOT NULL,
  CONSTRAINT pk_training_entry PRIMARY KEY (id),
  CONSTRAINT fk_training_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);
CREATE INDEX ix_training_seeker ON training_entry (job_seeker_id);

CREATE TABLE social_link (
  job_seeker_id uuid          NOT NULL,
  position      smallint      NOT NULL,
  label         varchar(50)   NOT NULL,
  url           varchar(2048) NOT NULL,
  CONSTRAINT pk_social_link PRIMARY KEY (job_seeker_id, position),
  CONSTRAINT fk_social_link_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);

CREATE TABLE resume (
  id            uuid        NOT NULL,
  job_seeker_id uuid        NOT NULL,
  document_id   uuid        NOT NULL,
  file_type     varchar(8)  NOT NULL,
  uploaded_at   timestamptz NOT NULL,
  is_current    boolean     NOT NULL,
  CONSTRAINT pk_resume PRIMARY KEY (id),
  CONSTRAINT fk_resume_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX uq_resume_current ON resume (job_seeker_id) WHERE is_current;

CREATE TABLE profile_suggestion (
  job_seeker_id    uuid         NOT NULL,
  field_id         uuid         NOT NULL,
  resume_id        uuid         NOT NULL,
  parsed_resume_id uuid         NOT NULL,
  section          varchar(16)  NOT NULL,
  raw_value        text         NOT NULL,
  normalized_value varchar(256) NULL,
  confidence       smallint     NOT NULL CHECK (confidence BETWEEN 0 AND 100),
  needs_review     boolean      NOT NULL,
  position         smallint     NOT NULL,
  CONSTRAINT pk_profile_suggestion PRIMARY KEY (job_seeker_id, field_id),
  CONSTRAINT fk_suggestion_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);

CREATE TABLE parse_decision (
  job_seeker_id   uuid        NOT NULL,
  resume_id       uuid        NOT NULL,
  field_id        uuid        NOT NULL,
  decision        varchar(12) NOT NULL,
  corrected_value text        NULL,
  decided_at      timestamptz NOT NULL,
  CONSTRAINT pk_parse_decision PRIMARY KEY (job_seeker_id, field_id),
  CONSTRAINT fk_decision_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);
CREATE INDEX ix_parse_decision_resume ON parse_decision (job_seeker_id, resume_id);

CREATE TABLE supplementary_document (
  document_id   uuid         NOT NULL,
  job_seeker_id uuid         NOT NULL,
  display_name  varchar(200) NOT NULL,
  uploaded_at   timestamptz  NOT NULL,
  position      smallint     NOT NULL,
  CONSTRAINT pk_supplementary_document PRIMARY KEY (document_id),
  CONSTRAINT fk_supp_doc_seeker FOREIGN KEY (job_seeker_id)
    REFERENCES job_seeker (id) ON DELETE CASCADE
);
CREATE INDEX ix_supp_doc_seeker ON supplementary_document (job_seeker_id);
