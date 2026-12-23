package org.jobsite.taxonomy.domain.model;

/** Lifecycle of a taxonomy item: ACTIVE → RETIRED, never deleted (BC-02 §5.7, INV-BC02-04). */
public enum TaxonomyItemStatus {
  ACTIVE,
  RETIRED
}
