-- BC-11 Matching and Recommendation: schema matching (package section 11).
-- Table names are unqualified: Flyway runs with the module schema as default (R22, R23).
-- No foreign key leaves the schema; child tables reference their parents inside it.

-- ------------------------------------------------------------------ projections

CREATE TABLE seeker_matching_view (
  job_seeker_id           uuid        NOT NULL,
  profile                 jsonb,
  profile_version         int         NOT NULL DEFAULT 0,
  preference              jsonb,
  preference_revision     int         NOT NULL DEFAULT 0,
  preference_changed_at   timestamptz,
  visible_to_employers    boolean     NOT NULL,
  active                  boolean     NOT NULL,
  behavior_consent        boolean     NOT NULL DEFAULT false,
  behavior_consent_changed_at timestamptz,
  education_rank          int,
  total_experience_years  int,
  updated_at              timestamptz NOT NULL,
  CONSTRAINT pk_seeker_matching_view PRIMARY KEY (job_seeker_id)
);

CREATE INDEX ix_smv_candidate ON seeker_matching_view (active, visible_to_employers);

CREATE TABLE seeker_matching_skill (
  job_seeker_id uuid        NOT NULL,
  skill_code    varchar(64) NOT NULL,
  CONSTRAINT pk_seeker_matching_skill PRIMARY KEY (job_seeker_id, skill_code),
  CONSTRAINT fk_sms_view FOREIGN KEY (job_seeker_id)
    REFERENCES seeker_matching_view (job_seeker_id) ON DELETE CASCADE
);

CREATE INDEX ix_sms_skill ON seeker_matching_skill (skill_code);

CREATE TABLE seeker_matching_location (
  job_seeker_id    uuid         NOT NULL,
  governorate_code varchar(64)  NOT NULL,
  locality_code    varchar(128),
  CONSTRAINT fk_sml_view FOREIGN KEY (job_seeker_id)
    REFERENCES seeker_matching_view (job_seeker_id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uq_sml_location
  ON seeker_matching_location (job_seeker_id, governorate_code, coalesce(locality_code, ''));
CREATE INDEX ix_sml_gov ON seeker_matching_location (governorate_code);

CREATE TABLE job_matching_view (
  job_posting_id          uuid        NOT NULL,
  employer_id             uuid,
  profile                 jsonb,
  profile_version         int         NOT NULL DEFAULT 0,
  status_recommendable    boolean     NOT NULL,
  employer_active         boolean     NOT NULL DEFAULT true,
  archived                boolean     NOT NULL DEFAULT false,
  updated_at              timestamptz NOT NULL,
  CONSTRAINT pk_job_matching_view PRIMARY KEY (job_posting_id)
);

CREATE INDEX ix_jmv_employer ON job_matching_view (employer_id);
CREATE INDEX ix_jmv_recommendable ON job_matching_view (status_recommendable, employer_active);

CREATE TABLE behavior_signal (
  job_seeker_id  uuid          NOT NULL,
  job_posting_id uuid          NOT NULL,
  total_weight   numeric(12,3) NOT NULL,
  signal_count   int           NOT NULL,
  last_signal_at timestamptz   NOT NULL,
  CONSTRAINT pk_behavior_signal PRIMARY KEY (job_seeker_id, job_posting_id)
);

CREATE INDEX ix_bs_job ON behavior_signal (job_posting_id);

-- ------------------------------------------------------------------ policy and seed

CREATE TABLE matching_policy (
  id      varchar(16) NOT NULL,
  version bigint      NOT NULL,
  CONSTRAINT pk_matching_policy PRIMARY KEY (id)
);

CREATE TABLE matching_policy_version (
  policy_id        varchar(16) NOT NULL,
  number           int         NOT NULL,
  weights          jsonb       NOT NULL,
  threshold        smallint    NOT NULL,
  shortlist_size   int         NOT NULL,
  status           varchar(16) NOT NULL,
  changed_by       uuid,
  changed_at       timestamptz NOT NULL,
  reason           text        NOT NULL,
  rolled_back_from int,
  CONSTRAINT pk_matching_policy_version PRIMARY KEY (policy_id, number),
  CONSTRAINT fk_mpv_policy FOREIGN KEY (policy_id) REFERENCES matching_policy (id),
  CONSTRAINT ck_mpv_threshold CHECK (threshold BETWEEN 0 AND 100),
  CONSTRAINT ck_mpv_status CHECK (status IN ('ACTIVE', 'SUPERSEDED'))
);

CREATE UNIQUE INDEX uq_mpv_active ON matching_policy_version (policy_id) WHERE status = 'ACTIVE';

INSERT INTO matching_policy (id, version) VALUES ('PLATFORM', 0);

INSERT INTO matching_policy_version
  (policy_id, number, weights, threshold, shortlist_size, status, changed_by, changed_at, reason, rolled_back_from)
VALUES
  ('PLATFORM', 1,
   '{"SKILLS":"0.40","EXPERIENCE":"0.20","EDUCATION":"0.15","LOCATION":"0.10","SALARY":"0.10","TRAINING":"0.05"}'::jsonb,
   60, 100, 'ACTIVE', NULL, now(), 'initial policy', NULL);

-- ------------------------------------------------------------------ match

CREATE TABLE match (
  job_seeker_id          uuid        NOT NULL,
  job_posting_id         uuid        NOT NULL,
  employer_id            uuid,
  overall_score          smallint    NOT NULL,
  breakdown              jsonb       NOT NULL,
  fit_insight            jsonb       NOT NULL,
  policy_version         int         NOT NULL,
  seeker_profile_version int         NOT NULL,
  preference_revision    int         NOT NULL DEFAULT 0,
  job_profile_version    int         NOT NULL,
  state                  varchar(20) NOT NULL,
  computed_at            timestamptz NOT NULL,
  version                bigint      NOT NULL,
  CONSTRAINT pk_match PRIMARY KEY (job_seeker_id, job_posting_id),
  CONSTRAINT ck_match_score CHECK (overall_score BETWEEN 0 AND 100),
  CONSTRAINT ck_match_state CHECK (state IN ('ABOVE_THRESHOLD', 'BELOW_THRESHOLD', 'WITHDRAWN'))
);

CREATE INDEX ix_match_seeker ON match (job_seeker_id, state, overall_score DESC);
CREATE INDEX ix_match_job ON match (job_posting_id, state, overall_score DESC);

-- ------------------------------------------------------------------ shortlist, talent pool

CREATE TABLE shortlist (
  job_posting_id          uuid        NOT NULL,
  employer_id             uuid        NOT NULL,
  active_view             boolean     NOT NULL DEFAULT true,
  generated_policy_version int,
  generated_at            timestamptz,
  version                 bigint      NOT NULL,
  CONSTRAINT pk_shortlist PRIMARY KEY (job_posting_id)
);

CREATE INDEX ix_shortlist_employer ON shortlist (employer_id);

CREATE TABLE shortlist_entry (
  job_posting_id     uuid        NOT NULL,
  job_seeker_id      uuid        NOT NULL,
  origin             varchar(12) NOT NULL,
  rank_at_generation int,
  sort_order         int         NOT NULL DEFAULT 0,
  added_at           timestamptz NOT NULL,
  added_by           uuid,
  CONSTRAINT pk_shortlist_entry PRIMARY KEY (job_posting_id, job_seeker_id),
  CONSTRAINT fk_se_shortlist FOREIGN KEY (job_posting_id)
    REFERENCES shortlist (job_posting_id) ON DELETE CASCADE,
  CONSTRAINT ck_se_origin CHECK (origin IN ('GENERATED', 'MANUAL')),
  CONSTRAINT ck_se_rank CHECK ((origin = 'MANUAL') = (rank_at_generation IS NULL))
);

CREATE INDEX ix_se_seeker ON shortlist_entry (job_seeker_id);

CREATE TABLE shortlist_removed_seeker (
  job_posting_id uuid        NOT NULL,
  job_seeker_id  uuid        NOT NULL,
  removed_at     timestamptz NOT NULL,
  CONSTRAINT pk_shortlist_removed_seeker PRIMARY KEY (job_posting_id, job_seeker_id),
  CONSTRAINT fk_srs_shortlist FOREIGN KEY (job_posting_id)
    REFERENCES shortlist (job_posting_id) ON DELETE CASCADE
);

CREATE INDEX ix_srs_seeker ON shortlist_removed_seeker (job_seeker_id);

CREATE TABLE talent_pool (
  employer_id uuid        NOT NULL,
  created_at  timestamptz NOT NULL,
  version     bigint      NOT NULL,
  CONSTRAINT pk_talent_pool PRIMARY KEY (employer_id)
);

CREATE TABLE talent_pool_member (
  employer_id   uuid        NOT NULL,
  job_seeker_id uuid        NOT NULL,
  added_at      timestamptz NOT NULL,
  added_by      uuid        NOT NULL,
  CONSTRAINT pk_talent_pool_member PRIMARY KEY (employer_id, job_seeker_id),
  CONSTRAINT fk_tpm_pool FOREIGN KEY (employer_id)
    REFERENCES talent_pool (employer_id) ON DELETE CASCADE
);

CREATE INDEX ix_tpm_seeker ON talent_pool_member (job_seeker_id);

-- ------------------------------------------------------------------ qualification requirement

CREATE TABLE job_qualification_requirement (
  job_posting_id       uuid         NOT NULL,
  employer_id          uuid         NOT NULL,
  min_education_code   varchar(64),
  min_education_rank   int,
  min_years_experience int,
  updated_at           timestamptz  NOT NULL,
  updated_by           uuid         NOT NULL,
  version              bigint       NOT NULL,
  CONSTRAINT pk_job_qualification_requirement PRIMARY KEY (job_posting_id),
  CONSTRAINT ck_jqr_years CHECK (min_years_experience BETWEEN 0 AND 60)
);

CREATE TABLE jqr_mandatory_skill (
  job_posting_id uuid        NOT NULL,
  skill_code     varchar(64) NOT NULL,
  CONSTRAINT pk_jqr_mandatory_skill PRIMARY KEY (job_posting_id, skill_code),
  CONSTRAINT fk_jqr_skill FOREIGN KEY (job_posting_id)
    REFERENCES job_qualification_requirement (job_posting_id) ON DELETE CASCADE
);

-- ------------------------------------------------------------------ recommendation, outcome

CREATE TABLE recommendation (
  id                    uuid        NOT NULL,
  job_seeker_id         uuid        NOT NULL,
  job_posting_id        uuid        NOT NULL,
  reason_type           varchar(16) NOT NULL,
  top_criteria          jsonb       NOT NULL,
  channel               varchar(16) NOT NULL,
  state                 varchar(12) NOT NULL,
  match_score_at_issue  smallint    NOT NULL,
  batch_week            date,
  issued_at             timestamptz NOT NULL,
  state_changed_at      timestamptz NOT NULL,
  version               bigint      NOT NULL,
  CONSTRAINT pk_recommendation PRIMARY KEY (id),
  CONSTRAINT ck_rec_batch CHECK ((channel = 'WEEKLY_DIGEST') = (batch_week IS NOT NULL))
);

CREATE UNIQUE INDEX uq_rec_inapp
  ON recommendation (job_seeker_id, job_posting_id) WHERE channel = 'IN_APP';
CREATE UNIQUE INDEX uq_rec_weekly
  ON recommendation (job_seeker_id, job_posting_id, batch_week) WHERE channel = 'WEEKLY_DIGEST';
CREATE INDEX ix_rec_seeker ON recommendation (job_seeker_id, issued_at DESC);

CREATE TABLE match_outcome (
  job_seeker_id         uuid        NOT NULL,
  job_posting_id        uuid        NOT NULL,
  application_id        uuid        NOT NULL,
  applied_at            timestamptz,
  hired_at              timestamptz,
  score_at_hire         smallint,
  policy_version_at_hire int,
  CONSTRAINT pk_match_outcome PRIMARY KEY (job_seeker_id, job_posting_id)
);

-- ------------------------------------------------------------------ background work

CREATE TABLE recalculation_task (
  id            bigint GENERATED ALWAYS AS IDENTITY,
  task_type     varchar(16) NOT NULL,
  target_id     uuid,
  status        varchar(12) NOT NULL,
  attempts      int         NOT NULL DEFAULT 0,
  available_at  timestamptz NOT NULL,
  created_at    timestamptz NOT NULL,
  last_error    text,
  claimed_until timestamptz,
  CONSTRAINT pk_recalculation_task PRIMARY KEY (id),
  CONSTRAINT ck_task_type CHECK (task_type IN
    ('SEEKER', 'JOB', 'JOB_WITHDRAW', 'ALL', 'SHORTLIST', 'SHORTLIST_VIEW', 'SEEKER_CLEANUP')),
  CONSTRAINT ck_task_status CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'FAILED'))
);

CREATE UNIQUE INDEX uq_task_pending
  ON recalculation_task (task_type, coalesce(target_id, '00000000-0000-0000-0000-000000000000'))
  WHERE status = 'PENDING';
CREATE INDEX ix_task_ready ON recalculation_task (status, available_at);
CREATE INDEX ix_task_target ON recalculation_task (target_id);

CREATE TABLE weekly_batch_run (
  batch_week     date        NOT NULL,
  started_at     timestamptz NOT NULL,
  last_seeker_id uuid,
  completed_at   timestamptz,
  CONSTRAINT pk_weekly_batch_run PRIMARY KEY (batch_week)
);
