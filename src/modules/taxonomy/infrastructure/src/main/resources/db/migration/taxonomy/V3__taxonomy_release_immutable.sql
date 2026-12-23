-- INV-BC02-08: a published release is immutable (no UPDATE, no DELETE).
CREATE FUNCTION reject_release_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'taxonomy releases are immutable (% on %)', TG_OP, TG_TABLE_NAME;
END
$$;

CREATE TRIGGER taxonomy_release_immutable
  BEFORE UPDATE OR DELETE ON taxonomy_release
  FOR EACH ROW EXECUTE FUNCTION reject_release_change();

CREATE TRIGGER taxonomy_release_change_immutable
  BEFORE UPDATE OR DELETE ON taxonomy_release_change
  FOR EACH ROW EXECUTE FUNCTION reject_release_change();
