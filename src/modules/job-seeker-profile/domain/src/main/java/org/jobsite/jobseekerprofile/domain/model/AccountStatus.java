package org.jobsite.jobseekerprofile.domain.model;

/** Account state machine (package §5.1.a). */
public enum AccountStatus {
  PENDING_ACTIVATION,
  ACTIVE,
  DEACTIVATED,
  DELETION_REQUESTED,
  DELETED
}
