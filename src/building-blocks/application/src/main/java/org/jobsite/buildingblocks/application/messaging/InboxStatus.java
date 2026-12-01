package org.jobsite.buildingblocks.application.messaging;

/** Status of an inbox row (Foundations §6.3). */
public enum InboxStatus {
  /** Received, not yet handled. */
  RECEIVED,
  /** Handled successfully. */
  PROCESSED,
  /** Business rejection; not retried, does not block. */
  REJECTED,
  /** Failed (exception or UNAVAILABLE); retried after the backoff; blocks the aggregate. */
  FAILED,
  /** Failed {@code max-attempts} times; parked until replayed; blocks the aggregate. */
  DEAD
}
