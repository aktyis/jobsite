package org.jobsite.employer.domain.model;

/** An officer decision on a verification request (package §5.2). */
public enum DecisionType {
  APPROVED,
  REJECTED,
  CONTACTED,
  RETURNED_TO_REVIEW
}
