package org.jobsite.activitytracking.domain.model;

/** State of a retention purge run (INV-BC10-08). */
public enum PurgeRunStatus {
  RUNNING,
  COMPLETED,
  FAILED
}
