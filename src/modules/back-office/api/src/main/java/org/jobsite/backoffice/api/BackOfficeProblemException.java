package org.jobsite.backoffice.api;

import org.jobsite.buildingblocks.domain.Error;
import org.springframework.http.HttpStatus;

/** A problem whose status is not the one of an error kind (405, 406). */
final class BackOfficeProblemException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final HttpStatus status;

  @SuppressWarnings("serial") // never serialized
  private final transient Error error;

  BackOfficeProblemException(HttpStatus status, Error error) {
    super(error.code(), null, false, false);
    this.status = status;
    this.error = error;
  }

  HttpStatus status() {
    return status;
  }

  Error error() {
    return error;
  }
}
