package org.jobsite.partnerintegration.domain.model;

/** Result of processing one row (Q-BC08-P07). */
public sealed interface RowOutcome {

  /** The row was published as #35. */
  record Accepted(ExternalJobRef ref) implements RowOutcome {}

  /** The row is unchanged since the last accepted import; nothing was published. */
  record Unchanged(ExternalJobRef ref) implements RowOutcome {}

  /** The row was refused; it is reported with its row number. */
  record Rejected(String code, String field, String message) implements RowOutcome {}
}
