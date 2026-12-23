-- BC-14 audit log (package section 11, INV-BC14-01, 02). Insert-only: a trigger rejects UPDATE and
-- DELETE for every role. No foreign keys: target ids are plain columns (R24).
CREATE TABLE back_office.admin_audit_entry (
  id                uuid         NOT NULL,
  admin_id          uuid         NOT NULL,
  action            varchar(48)  NOT NULL,
  target_type       varchar(32)  NOT NULL,
  target_id         varchar(200) NOT NULL,
  reason            varchar(1000),
  before_value      jsonb,
  after_value       jsonb,
  outcome           varchar(16)  NOT NULL,
  owner_error_code  varchar(100),
  source            varchar(16)  NOT NULL,
  correlation_id    uuid         NOT NULL,
  at                timestamptz  NOT NULL,
  version           bigint       NOT NULL DEFAULT 0,
  CONSTRAINT pk_admin_audit_entry PRIMARY KEY (id)
);

CREATE INDEX ix_audit_admin_at ON back_office.admin_audit_entry (admin_id, at DESC);
CREATE INDEX ix_audit_action_at ON back_office.admin_audit_entry (action, at DESC);
CREATE INDEX ix_audit_target ON back_office.admin_audit_entry (target_type, target_id, at DESC);
CREATE INDEX ix_audit_at ON back_office.admin_audit_entry (at DESC);
CREATE INDEX ix_audit_correlation ON back_office.admin_audit_entry (correlation_id);
-- one audit entry per owner event of a kind (INV-BC14-11): the second writer finds the first
CREATE UNIQUE INDEX uq_audit_owner_event
  ON back_office.admin_audit_entry (action, target_type, target_id)
  WHERE source = 'OWNER_EVENT';

CREATE FUNCTION back_office.reject_audit_mutation() RETURNS trigger
  LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'audit entries are immutable';
END;
$$;

CREATE TRIGGER trg_admin_audit_entry_immutable
  BEFORE UPDATE OR DELETE ON back_office.admin_audit_entry
  FOR EACH ROW EXECUTE FUNCTION back_office.reject_audit_mutation();
