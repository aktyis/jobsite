package org.jobsite.employer.domain.model;

/** State of a verification request (package §5.2). */
public enum VerificationState {
  AUTO_CHECK_PENDING,
  MANUAL_REVIEW,
  CONTACTED,
  VERIFIED,
  REJECTED;

  /** Open states: at most one open request per employer (INV-07). */
  public boolean isOpen() {
    return this != VERIFIED && this != REJECTED;
  }
}
