package org.jobsite.employer.domain.model;

/** State machine 5.1.b, the verification status of an employer. */
public enum VerificationStatus {
  UNVERIFIED,
  PENDING,
  VERIFIED,
  REVOKED
}
