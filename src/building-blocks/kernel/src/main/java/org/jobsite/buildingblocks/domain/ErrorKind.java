package org.jobsite.buildingblocks.domain;

/**
 * Category of an expected failure (Foundations §5.3). Decides the HTTP status (§9.1) and the inbox
 * handling of a subscriber's failure (§6.3: only {@link #UNAVAILABLE} is retried).
 */
public enum ErrorKind {
  /** Invalid input; HTTP 400. */
  VALIDATION,
  /** Unknown resource; HTTP 404. */
  NOT_FOUND,
  /** Authenticated but not allowed; HTTP 403. */
  FORBIDDEN,
  /** Missing or invalid credentials; HTTP 401. */
  UNAUTHENTICATED,
  /** Uniqueness or duplicate conflict; HTTP 409. */
  CONFLICT,
  /** Operation not allowed in the current state; HTTP 409. */
  INVALID_STATE,
  /** Too many requests; HTTP 429. */
  RATE_LIMITED,
  /** A dependency (external port) is down; HTTP 503; retried by the inbox. */
  UNAVAILABLE
}
