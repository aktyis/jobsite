package org.jobsite.taxonomy.domain.model;

/** State of the draft change set: OPEN → PUBLISHED (BC-02 §5.6, §5.7). */
public enum ChangeSetStatus {
  OPEN,
  PUBLISHED
}
