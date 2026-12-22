-- BC-08 Partner Integration baseline (package §11). Unqualified names: ModuleFlywayMigrator sets
-- search_path = partner_integration. Kernel outbox/inbox come from the kernel migration.

CREATE TABLE partner_job_site (
  id                      uuid          PRIMARY KEY,
  organization_name       varchar(200)  NOT NULL,
  website                 varchar(2048) NOT NULL,
  contact_name            varchar(200)  NOT NULL,
  contact_email           varchar(254)  NOT NULL,
  contact_phone           varchar(20),
  contact_user_account_id uuid          NOT NULL,
  mol_recommended         boolean       NOT NULL DEFAULT false,
  status                  varchar(20)   NOT NULL,
  suspension_reason       text,
  registered_at           timestamptz   NOT NULL,
  approved_at             timestamptz,
  version                 bigint        NOT NULL DEFAULT 0
);

-- INV-BC08-01: one partner per website; case-insensitive, a bare trailing slash is ignored.
-- Must stay in step with WebsiteUrl.uniquenessKey().
CREATE UNIQUE INDEX uq_partner_website
  ON partner_job_site (lower(regexp_replace(website, '^([a-z]+://[^/?#]+)/$', '\1', 'i')));
CREATE INDEX ix_partner_status ON partner_job_site (status);
-- INV-BC08-12 (G-XQ-13): one partner per contact user.
CREATE UNIQUE INDEX uq_partner_contact_user ON partner_job_site (contact_user_account_id);

CREATE TABLE data_mapping_version (
  partner_id   uuid        NOT NULL REFERENCES partner_job_site (id),
  version      integer     NOT NULL,
  state        varchar(10) NOT NULL,
  saved_at     timestamptz NOT NULL,
  activated_at timestamptz,
  retired_at   timestamptz,
  PRIMARY KEY (partner_id, version)
);

-- INV-BC08-04 / INV-BC08-09: at most one ACTIVE and one DRAFT version per partner.
CREATE UNIQUE INDEX uq_mapping_one_active ON data_mapping_version (partner_id) WHERE state = 'ACTIVE';
CREATE UNIQUE INDEX uq_mapping_one_draft ON data_mapping_version (partner_id) WHERE state = 'DRAFT';

CREATE TABLE field_mapping (
  partner_id     uuid         NOT NULL,
  version        integer      NOT NULL,
  standard_field varchar(40)  NOT NULL,
  partner_field  varchar(200) NOT NULL,
  transform      jsonb,
  PRIMARY KEY (partner_id, version, standard_field),
  FOREIGN KEY (partner_id, version) REFERENCES data_mapping_version (partner_id, version)
);

CREATE TABLE external_job_reference (
  partner_id        uuid         NOT NULL REFERENCES partner_job_site (id),
  external_job_ref  varchar(255) NOT NULL,
  last_payload_hash char(64)     NOT NULL,
  first_imported_at timestamptz  NOT NULL,
  last_imported_at  timestamptz  NOT NULL,
  PRIMARY KEY (partner_id, external_job_ref)
);

CREATE TABLE import_run (
  id                    uuid          PRIMARY KEY,
  partner_id            uuid          NOT NULL REFERENCES partner_job_site (id),
  started_by            uuid          NOT NULL,
  file_name             varchar(255)  NOT NULL,
  file_content          bytea,
  status                varchar(10)   NOT NULL,
  ignore_unchanged_hash boolean       NOT NULL DEFAULT false,
  reclaim_count         integer       NOT NULL DEFAULT 0,
  queued_at             timestamptz   NOT NULL,
  started_at            timestamptz,
  finished_at           timestamptz,
  total_rows            integer       NOT NULL DEFAULT 0,
  accepted              integer       NOT NULL DEFAULT 0,
  rejected              integer       NOT NULL DEFAULT 0,
  unchanged             integer       NOT NULL DEFAULT 0
);

CREATE INDEX ix_import_run_partner ON import_run (partner_id, queued_at);
CREATE INDEX ix_import_run_queue ON import_run (queued_at) WHERE status IN ('QUEUED', 'RUNNING');
-- Q-BC08-P09: one RUNNING run per partner.
CREATE UNIQUE INDEX uq_import_run_one_running ON import_run (partner_id) WHERE status = 'RUNNING';

CREATE TABLE import_row_error (
  import_run_id uuid         NOT NULL REFERENCES import_run (id),
  row_number    integer      NOT NULL,
  code          varchar(80)  NOT NULL,
  field         varchar(60),
  message       text         NOT NULL,
  PRIMARY KEY (import_run_id, row_number, code)
);
