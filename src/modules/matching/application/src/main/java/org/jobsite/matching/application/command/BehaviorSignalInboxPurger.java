package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Port of the seeker purge (P07 of P3-BC11-DEFAULTS): deletes the processed payloads of the seeker
 * that BC-11 keeps in its inbox (#37 behavior signals and #6 preferences, every status). Never the
 * row of the #8 being processed and never an outbox row.
 */
public interface BehaviorSignalInboxPurger {

  /** Deletes the rows in the caller's transaction; returns how many were deleted. */
  int deleteSeekerPayloadsOf(JobSeekerId seeker);
}
