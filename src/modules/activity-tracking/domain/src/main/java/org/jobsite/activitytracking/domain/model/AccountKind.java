package org.jobsite.activitytracking.domain.model;

/**
 * Account type of a {@code UserAccountActivated}; {@code STAFF} is never an activity (Q-BC10-P04).
 */
public enum AccountKind {
  SEEKER,
  EMPLOYER,
  STAFF
}
