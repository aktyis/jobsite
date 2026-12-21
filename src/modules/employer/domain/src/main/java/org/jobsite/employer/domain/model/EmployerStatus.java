package org.jobsite.employer.domain.model;

/** State machine 5.1.a of the employer account (package §5.1). */
public enum EmployerStatus {
  PENDING_ACTIVATION,
  ACTIVE,
  DEACTIVATED,
  BANNED
}
