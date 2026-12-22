package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Saves a candidate in the talent pool of the employer. */
public record AddCandidateToTalentPool(Actor actor, JobSeekerId seeker) implements Command<Void> {}
