package org.jobsite.notification.domain.model;

/** Where the address of a delivery comes from. */
public enum ContactSource {
  /** BC-01 contact lookup at send time. */
  LOOKUP,
  /** The deletion snapshot (the account no longer has a contact). */
  DELETION_SNAPSHOT
}
