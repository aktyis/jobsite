package org.jobsite.taxonomy.domain.model;

/**
 * Thrown by a BC-02 repository when a write lost a race with a concurrent writer: a stale
 * optimistic-lock version or a unique constraint (for example {@code ux_change_set_open} when two
 * administrators open the draft at the same moment). Handlers map it to a 409 module code ({@code
 * TAXONOMY_CONCURRENT_PUBLISH} for publish, Q-BC02-P07; {@code TAXONOMY_CHANGE_CONFLICT}
 * otherwise).
 */
public final class TaxonomyWriteConflictException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public TaxonomyWriteConflictException(String message, Throwable cause) {
    super(message, cause);
  }
}
