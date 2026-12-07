-- INV-BC01-13: the access log is append-only. Dropping a partition (retention) is DDL, not a row
-- delete, so it is not affected.
CREATE FUNCTION reject_change() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'access_log_entry is append-only';
END $$ LANGUAGE plpgsql;

CREATE TRIGGER access_log_entry_append_only
  BEFORE UPDATE OR DELETE ON access_log_entry
  FOR EACH ROW EXECUTE FUNCTION reject_change();
