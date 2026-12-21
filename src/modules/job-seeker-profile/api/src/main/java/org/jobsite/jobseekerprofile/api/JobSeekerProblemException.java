package org.jobsite.jobseekerprofile.api;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;
import org.springframework.http.HttpStatus;

/**
 * A failure answered with a BC-04 status and the problem extensions of package §12 ({@code
 * loginUrl}, {@code recoveryUrl}, {@code missing}, {@code allowedTypes}, {@code maxBytes}, {@code
 * errors}). HTTP layer only.
 */
final class JobSeekerProblemException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final HttpStatus status;

  @SuppressWarnings("serial")
  private final Error error;

  @SuppressWarnings("serial")
  private final Map<String, Object> extensions;

  JobSeekerProblemException(HttpStatus status, Error error, Map<String, Object> extensions) {
    super(error.code(), null, false, false);
    this.status = Objects.requireNonNull(status, "status");
    this.error = error;
    this.extensions = extensions == null ? Map.of() : new LinkedHashMap<>(extensions);
  }

  HttpStatus status() {
    return status;
  }

  Error error() {
    return error;
  }

  Map<String, Object> extensions() {
    return extensions;
  }
}
