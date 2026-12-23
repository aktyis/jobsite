package org.jobsite.matching.application.command;

/** Why a job stopped being recommendable. */
public enum NotRecommendableCause {
  PAUSED,
  EXPIRED,
  ARCHIVED,
  SUSPENDED
}
