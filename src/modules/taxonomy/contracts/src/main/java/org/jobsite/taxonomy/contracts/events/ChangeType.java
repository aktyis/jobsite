package org.jobsite.taxonomy.contracts.events;

/** Kind of change in a {@link TaxonomyChange} (#36, TD §11.1). */
public enum ChangeType {
  ADDED,
  RENAMED,
  RETIRED,
  SYNONYM_CHANGED
}
