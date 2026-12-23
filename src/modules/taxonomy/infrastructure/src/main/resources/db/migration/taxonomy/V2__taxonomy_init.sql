-- BC-02 taxonomy schema (package §11; Q-BC02-P01: package V1..V4 shifted to V2..V5).
-- Unqualified names: Flyway sets search_path to schema taxonomy (Foundations §7.4).
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE skill (
  skill_code              varchar(64)  PRIMARY KEY,
  label_ar                varchar(200) NOT NULL,
  label_en                varchar(200) NOT NULL,
  label_ar_norm           varchar(200) NOT NULL,
  label_en_norm           varchar(200) NOT NULL,
  skill_type              varchar(8)   NOT NULL,
  status                  varchar(8)   NOT NULL,
  replaced_by             varchar(64),
  external_ref            varchar(512),
  introduced_in_version   bigint       NOT NULL,
  last_changed_in_version bigint       NOT NULL,
  retired_in_version      bigint,
  version                 bigint       NOT NULL
);
CREATE INDEX ix_skill_status ON skill (status);
CREATE INDEX ix_skill_label_ar_trgm ON skill USING gin (label_ar_norm gin_trgm_ops);
CREATE INDEX ix_skill_label_en_trgm ON skill USING gin (label_en_norm gin_trgm_ops);

CREATE TABLE skill_synonym (
  skill_code      varchar(64)  NOT NULL REFERENCES skill (skill_code),
  language        char(2)      NOT NULL,
  term            varchar(200) NOT NULL,
  normalized_term varchar(200) NOT NULL,
  active          boolean      NOT NULL,
  PRIMARY KEY (skill_code, language, normalized_term)
);
CREATE UNIQUE INDEX ux_synonym_active ON skill_synonym (language, normalized_term) WHERE active;
CREATE INDEX ix_synonym_term_trgm ON skill_synonym USING gin (normalized_term gin_trgm_ops);

CREATE TABLE occupation (
  occupation_code         varchar(64)  PRIMARY KEY,
  label_ar                varchar(200) NOT NULL,
  label_en                varchar(200) NOT NULL,
  label_ar_norm           varchar(200) NOT NULL,
  label_en_norm           varchar(200) NOT NULL,
  parent_code             varchar(64)  REFERENCES occupation (occupation_code),
  status                  varchar(8)   NOT NULL,
  replaced_by             varchar(64),
  external_ref            varchar(512),
  introduced_in_version   bigint       NOT NULL,
  last_changed_in_version bigint       NOT NULL,
  retired_in_version      bigint,
  version                 bigint       NOT NULL
);
CREATE INDEX ix_occupation_parent ON occupation (parent_code);
CREATE INDEX ix_occupation_label_ar_trgm ON occupation USING gin (label_ar_norm gin_trgm_ops);
CREATE INDEX ix_occupation_label_en_trgm ON occupation USING gin (label_en_norm gin_trgm_ops);

CREATE TABLE training_program (
  code                    varchar(64)  PRIMARY KEY,
  label_ar                varchar(200) NOT NULL,
  label_en                varchar(200) NOT NULL,
  label_ar_norm           varchar(200) NOT NULL,
  label_en_norm           varchar(200) NOT NULL,
  provider                varchar(200),
  status                  varchar(8)   NOT NULL,
  replaced_by             varchar(64),
  introduced_in_version   bigint       NOT NULL,
  last_changed_in_version bigint       NOT NULL,
  retired_in_version      bigint,
  version                 bigint       NOT NULL
);
CREATE INDEX ix_training_label_ar_trgm ON training_program USING gin (label_ar_norm gin_trgm_ops);
CREATE INDEX ix_training_label_en_trgm ON training_program USING gin (label_en_norm gin_trgm_ops);

CREATE TABLE reference_list (
  list_key varchar(48) PRIMARY KEY,
  ordered  boolean     NOT NULL,
  version  bigint      NOT NULL
);

CREATE TABLE reference_list_item (
  list_key              varchar(48)  NOT NULL REFERENCES reference_list (list_key),
  code                  varchar(64)  NOT NULL,
  label_ar              varchar(200) NOT NULL,
  label_en              varchar(200) NOT NULL,
  sort_order            int          NOT NULL,
  attributes            jsonb        NOT NULL DEFAULT '{}',
  status                varchar(8)   NOT NULL,
  introduced_in_version bigint       NOT NULL,
  retired_in_version    bigint,
  PRIMARY KEY (list_key, code)
);
-- INV-BC02-07 for ordered lists is enforced in the domain; this backstop holds for the ordered
-- lists only (unordered lists may repeat an order).
CREATE UNIQUE INDEX ux_ref_item_order ON reference_list_item (list_key, sort_order)
  WHERE status = 'ACTIVE' AND list_key IN ('EDUCATION_LEVEL', 'COMPANY_SIZE', 'LANGUAGE_LEVEL');
CREATE INDEX ix_ref_item_region ON reference_list_item ((attributes ->> 'region'))
  WHERE list_key = 'GOVERNORATE';

CREATE TABLE taxonomy_change_set (
  change_set_id     uuid        PRIMARY KEY,
  status            varchar(12) NOT NULL,
  opened_at         timestamptz NOT NULL,
  published_at      timestamptz,
  published_version bigint,
  version           bigint      NOT NULL
);
CREATE UNIQUE INDEX ux_change_set_open ON taxonomy_change_set ((true)) WHERE status = 'OPEN';

CREATE TABLE proposed_change (
  proposal_id   uuid         PRIMARY KEY,
  change_set_id uuid         NOT NULL REFERENCES taxonomy_change_set (change_set_id),
  item_type     varchar(20)  NOT NULL,
  item_code     varchar(120) NOT NULL,
  change_type   varchar(20)  NOT NULL,
  data          jsonb        NOT NULL,
  proposed_by   uuid         NOT NULL,
  proposed_at   timestamptz  NOT NULL,
  seq           int          NOT NULL
);
CREATE UNIQUE INDEX ux_proposal_item ON proposed_change (change_set_id, item_type, item_code);

CREATE TABLE taxonomy_release (
  version       bigint      PRIMARY KEY,
  change_set_id uuid,
  published_by  uuid        NOT NULL,
  published_at  timestamptz NOT NULL
);

CREATE TABLE taxonomy_release_change (
  version     bigint       NOT NULL REFERENCES taxonomy_release (version),
  seq         int          NOT NULL,
  item_type   varchar(20)  NOT NULL,
  item_code   varchar(120) NOT NULL,
  change_type varchar(20)  NOT NULL,
  PRIMARY KEY (version, seq)
);
CREATE INDEX ix_release_change_item ON taxonomy_release_change (item_type, item_code);
