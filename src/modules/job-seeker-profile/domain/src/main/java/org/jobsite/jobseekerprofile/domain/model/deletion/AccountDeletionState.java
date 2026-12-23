package org.jobsite.jobseekerprofile.domain.model.deletion;

/** State of the AccountDeletion process (Saga Catalog §2.2). */
public enum AccountDeletionState {
  STARTED,
  IN_PROGRESS,
  COMPLETED,
  STALLED
}
