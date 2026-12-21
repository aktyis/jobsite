package org.jobsite.jobseekerprofile.domain.model.deletion;

/** What recording an acknowledgment did. */
public enum AckOutcome {
  /** Already recorded, or the process is already COMPLETED: nothing changed. */
  IGNORED,
  /** Recorded; contexts still missing. */
  RECORDED,
  /** Recorded and it was the last missing one: the process is now COMPLETED. */
  COMPLETED
}
