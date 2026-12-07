package org.jobsite.taxonomy.domain.model;

/**
 * Kind of change in a release (BC-02 §5.5). A change of a reference item's order or attributes is
 * reported as {@link #RENAMED} (BC02-Q01).
 */
public enum ChangeType {
  ADDED,
  RENAMED,
  RETIRED,
  SYNONYM_CHANGED
}
