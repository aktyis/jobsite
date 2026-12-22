package org.jobsite.cvjobanalysis.application.command;

/** Why a seeker profile is rebuilt. */
public enum RebuildReason {
  PROFILE_UPDATED,
  PARSE_CONFIRMED,
  TAXONOMY,
  REACTIVATED
}
