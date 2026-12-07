package org.jobsite.taxonomy.domain.model;

/** Kind of taxonomy item a change refers to (BC-02 §5.5). */
public enum TaxonomyItemType {
  SKILL,
  OCCUPATION,
  TRAINING_PROGRAM,
  /** A reference-list item; its change code is {@code "<listKey>:<code>"}. */
  REFERENCE_ITEM
}
