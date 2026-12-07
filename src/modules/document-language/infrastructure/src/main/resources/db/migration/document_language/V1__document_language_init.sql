-- BC-03 Document & Language Services (package §11). outbox/inbox come from db/kernel/V0_1.
CREATE TABLE document (
  document_id       uuid          NOT NULL,
  owner_type        varchar(16)   NOT NULL,
  owner_id          uuid          NOT NULL,
  purpose           varchar(32)   NOT NULL,
  original_filename varchar(255)  NULL,
  content_type      varchar(100)  NOT NULL,
  size_bytes        bigint        NOT NULL,
  sha256            char(64)      NOT NULL,
  storage_key       varchar(512)  NOT NULL,
  uploaded_at       timestamptz   NOT NULL,
  deleted_at        timestamptz   NULL,
  CONSTRAINT pk_document PRIMARY KEY (document_id)
);

CREATE UNIQUE INDEX ux_document_storage_key ON document (storage_key);
CREATE INDEX ix_document_owner ON document (owner_type, owner_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_document_owner_purpose ON document (owner_type, owner_id, purpose)
  WHERE deleted_at IS NULL;
