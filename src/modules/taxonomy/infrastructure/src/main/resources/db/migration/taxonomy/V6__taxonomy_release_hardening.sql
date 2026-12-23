-- Code review BC-02 N6.
-- INV-BC02-09: one release per change set (the baseline release 1 has no change set; NULLs are
-- distinct in a unique index).
CREATE UNIQUE INDEX ux_release_change_set ON taxonomy_release (change_set_id);

-- INV-BC02-08: TRUNCATE bypasses the row triggers of V3; reject it too.
CREATE TRIGGER taxonomy_release_no_truncate
  BEFORE TRUNCATE ON taxonomy_release
  FOR EACH STATEMENT EXECUTE FUNCTION reject_release_change();

CREATE TRIGGER taxonomy_release_change_no_truncate
  BEFORE TRUNCATE ON taxonomy_release_change
  FOR EACH STATEMENT EXECUTE FUNCTION reject_release_change();

-- Code review BC-02 N5: ux_ref_item_order (V2) lists the ordered reference lists explicitly. Keep
-- it in step with ReferenceListKey.ordered() and reference_list.ordered when a list is added.
COMMENT ON INDEX ux_ref_item_order IS
  'INV-BC02-07 backstop for the ordered lists; keep in step with ReferenceListKey.ordered()';
