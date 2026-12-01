package org.jobsite.buildingblocks.sharedkernel;

/** Kind of caller (Foundations §5.2). */
public enum ActorType {
  /** An authenticated user account. */
  USER,
  /** An unauthenticated caller. */
  GUEST,
  /** The system itself: event handlers and scheduled jobs. */
  SYSTEM
}
