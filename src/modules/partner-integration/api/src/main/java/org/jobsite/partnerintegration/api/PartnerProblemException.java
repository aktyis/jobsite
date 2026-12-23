package org.jobsite.partnerintegration.api;

import java.util.Map;
import org.jobsite.buildingblocks.domain.Error;
import org.springframework.http.HttpStatus;

/** A BC-08 failure with an HTTP status and extra problem properties (P3-HTTP-STATUS). */
final class PartnerProblemException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final transient Error error;
  private final HttpStatus status;
  private final transient Map<String, Object> properties;

  PartnerProblemException(HttpStatus status, Error error, Map<String, Object> properties) {
    super(error.code(), null, false, false);
    this.status = status;
    this.error = error;
    this.properties = Map.copyOf(properties);
  }

  Error error() {
    return error;
  }

  HttpStatus status() {
    return status;
  }

  Map<String, Object> properties() {
    return properties;
  }
}
