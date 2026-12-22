package org.jobsite.activitytracking.domain.model;

/** Kind of a behavior signal (package §5.2). {@code DISMISSED} has no source event in Phase 1. */
public enum SignalType {
  VIEWED,
  SAVED,
  SEARCHED,
  APPLIED,
  DISMISSED,
  SHORTLISTED,
  ADDED_TO_POOL,
  HIRED
}
