package org.jobsite.taxonomy.api;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;
import org.springframework.http.HttpStatus;

/**
 * A failure answered with a module-specific status (P3-HTTP-STATUS: 413, 422 of BC-02 §12) and, for
 * a rejected import, the {@code rowErrors[]} extension (Q-BC02-T01). HTTP layer only.
 */
final class TaxonomyProblemException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final HttpStatus status;

  @SuppressWarnings("serial")
  private final Error error;

  @SuppressWarnings("serial")
  private final List<RowError> rowErrors;

  TaxonomyProblemException(HttpStatus status, Error error, List<RowError> rowErrors) {
    super(error.code(), null, false, false);
    this.status = Objects.requireNonNull(status, "status");
    this.error = error;
    this.rowErrors = rowErrors == null ? null : List.copyOf(rowErrors);
  }

  HttpStatus status() {
    return status;
  }

  Error error() {
    return error;
  }

  List<RowError> rowErrors() {
    return rowErrors;
  }

  /** One {@code rowErrors[]} entry. */
  record RowError(int row, String code, String errorCode) {}
}
