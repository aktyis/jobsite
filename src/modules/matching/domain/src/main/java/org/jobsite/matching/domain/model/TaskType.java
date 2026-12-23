package org.jobsite.matching.domain.model;

/** Kinds of background work in the recalculation queue. */
public enum TaskType {
  SEEKER,
  JOB,
  JOB_WITHDRAW,
  ALL,
  SHORTLIST,
  SHORTLIST_VIEW,
  SEEKER_CLEANUP
}
