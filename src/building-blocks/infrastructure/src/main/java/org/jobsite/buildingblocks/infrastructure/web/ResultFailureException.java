package org.jobsite.buildingblocks.infrastructure.web;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;

/**
 * Carries an expected failure from {@code ResultResponses} to {@link ProblemDetailsAdvice}, which
 * turns it into problem+json (Foundations §5.8, §9.1). HTTP layer only: handlers never throw it.
 */
public final class ResultFailureException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  @SuppressWarnings("serial") // records are not Serializable; never serialized
  private final Error error;

  /** Wraps the failure's error. */
  public ResultFailureException(Error error) {
    super(Objects.requireNonNull(error, "error").code(), null, false, false);
    this.error = error;
  }

  /** The failure's error. */
  public Error error() {
    return error;
  }
}
