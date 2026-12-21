-- BC-05 Employer baseline (package §11). Unqualified names: ModuleFlywayMigrator sets
-- search_path = employer. Kernel outbox/inbox come from the kernel migration.

CREATE TABLE employer (
  id                                   uuid         PRIMARY KEY,
  company_id                           varchar(32)  NOT NULL,
  registration_number                  varchar(32),
  vat_number                           varchar(32),
  email                                varchar(254) NOT NULL,
  mobile                               varchar(20)  NOT NULL,
  preferred_language                   varchar(2)   NOT NULL,
  registration_step                    varchar(20)  NOT NULL,
  status                               varchar(30)  NOT NULL,
  status_reason                        text,
  verification_status                  varchar(20)  NOT NULL,
  verification_method                  varchar(10),
  verified_at                          timestamptz,
  last_applied_verification_request_id uuid,
  name                                 varchar(200) NOT NULL,
  description                          text,
  description_language                 varchar(2),
  industry_code                        varchar(100),
  company_size_code                    varchar(100),
  governorate                          varchar(100),
  locality                             varchar(100),
  address_line                         varchar(300),
  website                              varchar(2048),
  logo_document_id                     uuid,
  registered_at                        timestamptz  NOT NULL,
  version                              bigint       NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uq_employer_company_id ON employer (company_id);
CREATE UNIQUE INDEX uq_employer_registration_number ON employer (registration_number)
  WHERE registration_number IS NOT NULL;
CREATE INDEX ix_employer_status ON employer (status, registered_at DESC);

CREATE TABLE company_image (
  employer_id  uuid NOT NULL REFERENCES employer (id) ON DELETE CASCADE,
  position     int  NOT NULL CONSTRAINT ck_company_image_position CHECK (position BETWEEN 0 AND 9),
  document_id  uuid NOT NULL,
  PRIMARY KEY (employer_id, position)
);

CREATE TABLE company_document (
  document_id   uuid         PRIMARY KEY,
  employer_id   uuid         NOT NULL REFERENCES employer (id) ON DELETE CASCADE,
  type          varchar(40)  NOT NULL,
  display_name  varchar(200) NOT NULL,
  uploaded_at   timestamptz  NOT NULL
);

CREATE INDEX ix_company_document_employer ON company_document (employer_id);

-- INV-06: one employer per user account, enforced by the primary key.
CREATE TABLE employer_membership (
  user_account_id  uuid        NOT NULL,
  employer_id      uuid        NOT NULL REFERENCES employer (id) ON DELETE CASCADE,
  role             varchar(20) NOT NULL,
  added_at         timestamptz NOT NULL,
  CONSTRAINT pk_employer_membership PRIMARY KEY (user_account_id)
);

CREATE INDEX ix_membership_employer ON employer_membership (employer_id, role, added_at);

CREATE TABLE membership_change (
  id                      bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  employer_id             uuid        NOT NULL,
  user_account_id         uuid        NOT NULL,
  change                  varchar(10) NOT NULL,
  role                    varchar(20) NOT NULL,
  acting_user_account_id  uuid,
  occurred_at             timestamptz NOT NULL
);

CREATE INDEX ix_membership_change_employer ON membership_change (employer_id, occurred_at);
